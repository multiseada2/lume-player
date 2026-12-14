package com.joao.lume.data.metadata

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class EditableMetadata(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val albumArtist: String? = null,
    val genre: String? = null,
    val year: Int? = null,
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    val composer: String? = null,
    val coverImageBytes: ByteArray? = null,
    val coverMimeType: String = "image/jpeg"
)

enum class AudioFormatSupport(val label: String, val supportsDirectWrite: Boolean) {
    MP3("MP3 (ID3v2.3)", true),
    FLAC("FLAC (Vorbis Comment)", true),
    M4A("M4A / MP4 (somente BD do app para evitar corrupção de stco)", false),
    UNSUPPORTED("Formato somente leitura no app", false)
}

sealed interface TagWriteResult {
    data class Success(val backupFilePath: String, val format: AudioFormatSupport) : TagWriteResult
    data class PermissionRequired(val intentSender: IntentSender, val message: String) : TagWriteResult
    data class UnsupportedFormat(val format: AudioFormatSupport, val reason: String) : TagWriteResult
    data class Error(val message: String, val restoredFromBackup: Boolean = false) : TagWriteResult
}

/**
 * Real binary audio metadata tag writer with mandatory safety backup and automatic rollback.
 *
 * Explicitly differentiates between App-DB edits (Room) and direct audio file edits:
 * - MP3: writes standard ID3v2.3 frames (TIT2, TPE1, TALB, TPE2, TCON, TYER, TRCK, TPOS, TCOM, APIC)
 *   preserving all MPEG audio frames byte-for-byte.
 * - FLAC: rewrites VORBIS_COMMENT (block type 4) and optional PICTURE (block type 6) while
 *   preserving STREAMINFO and all compressed audio frames byte-for-byte.
 * - M4A/other: transparently reports format limitation so Lume stores edits safely in Room DB
 *   without risking MP4 chunk-offset corruption.
 */
class AudioTagWriter(private val context: Context) {

    fun detectFormat(mimeType: String?, filePath: String?): AudioFormatSupport {
        val mime = mimeType.orEmpty().lowercase()
        val ext = filePath.orEmpty().substringAfterLast('.', "").lowercase()
        return when {
            mime.contains("mpeg") || mime.contains("mp3") || ext == "mp3" -> AudioFormatSupport.MP3
            mime.contains("flac") || ext == "flac" -> AudioFormatSupport.FLAC
            mime.contains("mp4") || mime.contains("m4a") || mime.contains("aac") || ext == "m4a" || ext == "mp4" ->
                AudioFormatSupport.M4A
            else -> AudioFormatSupport.UNSUPPORTED
        }
    }

    suspend fun writeTagsToAudioFile(
        trackId: String,
        contentUri: Uri,
        mimeType: String?,
        filePath: String?,
        metadata: EditableMetadata
    ): TagWriteResult = withContext(Dispatchers.IO) {
        val format = detectFormat(mimeType, filePath)
        if (!format.supportsDirectWrite) {
            return@withContext TagWriteResult.UnsupportedFormat(
                format = format,
                reason = if (format == AudioFormatSupport.M4A) {
                    "Arquivos M4A/MP4 são mantidos no banco de dados do Lume para preservar a integridade dos átomos de áudio."
                } else {
                    "Este formato de áudio não suporta gravação direta de tags. As alterações foram salvas no banco do Lume."
                }
            )
        }

        // 1. Read original file bytes safely
        val originalBytes = try {
            context.contentResolver.openInputStream(contentUri)?.use { it.readBytes() }
                ?: return@withContext TagWriteResult.Error("Não foi possível ler o arquivo de áudio original.")
        } catch (t: Throwable) {
            return@withContext TagWriteResult.Error("Falha ao ler arquivo original: ${t.message}")
        }

        if (originalBytes.size < 128) {
            return@withContext TagWriteResult.Error("Arquivo de áudio muito pequeno ou corrompido.")
        }

        // 2. Create safety backup BEFORE touching the target file
        val backupDir = File(context.filesDir, "tag_backups").apply { mkdirs() }
        val safeId = trackId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val backupFile = File(backupDir, "${safeId}.bak")
        if (!backupFile.exists()) {
            val tmpBak = File(backupDir, "${safeId}.bak.tmp")
            tmpBak.writeBytes(originalBytes)
            if (!tmpBak.renameTo(backupFile)) {
                tmpBak.copyTo(backupFile, overwrite = true)
                tmpBak.delete()
            }
        }

        // 3. Build modified audio payload in memory & validate integrity
        val updatedBytes = try {
            when (format) {
                AudioFormatSupport.MP3 -> writeId3v2Tags(originalBytes, metadata)
                AudioFormatSupport.FLAC -> writeFlacTags(originalBytes, metadata)
                else -> return@withContext TagWriteResult.UnsupportedFormat(format, "Formato não suportado.")
            }
        } catch (t: Throwable) {
            return@withContext TagWriteResult.Error("Erro ao gerar metadados ${format.label}: ${t.message}")
        }

        if (!verifyAudioIntegrity(updatedBytes, format)) {
            return@withContext TagWriteResult.Error("Verificação de integridade falhou; o arquivo original não foi alterado.")
        }

        // 4. Write to contentUri with Android 10/11+ Scoped Storage permission handling
        return@withContext try {
            context.contentResolver.openOutputStream(contentUri, "wt")?.use { out ->
                out.write(updatedBytes)
                out.flush()
            } ?: return@withContext TagWriteResult.Error("Não foi possível abrir o arquivo para gravação.")

            if (!filePath.isNullOrBlank()) {
                MediaScannerConnection.scanFile(context, arrayOf(filePath), null, null)
            }
            TagWriteResult.Success(backupFilePath = backupFile.absolutePath, format = format)
        } catch (rse: RecoverableSecurityException) {
            TagWriteResult.PermissionRequired(
                intentSender = rse.userAction.actionIntent.intentSender,
                message = "Permissão do sistema necessária para modificar o arquivo de áudio."
            )
        } catch (se: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val pendingIntent = MediaStore.createWriteRequest(context.contentResolver, listOf(contentUri))
                TagWriteResult.PermissionRequired(
                    intentSender = pendingIntent.intentSender,
                    message = "Autorize o Lume a gravar os metadados diretamente neste arquivo."
                )
            } else {
                TagWriteResult.Error("Sem permissão de escrita no arquivo: ${se.message}")
            }
        } catch (t: Throwable) {
            // Attempt automatic rollback from backup
            val restored = restoreBytesToUri(contentUri, backupFile)
            TagWriteResult.Error(
                message = "Erro ao gravar arquivo: ${t.message ?: "falha de E/S"}",
                restoredFromBackup = restored
            )
        }
    }

    suspend fun restoreFromBackup(contentUri: Uri, backupFilePath: String?): Boolean = withContext(Dispatchers.IO) {
        if (backupFilePath.isNullOrBlank()) return@withContext false
        val backupFile = File(backupFilePath)
        if (!backupFile.exists() || backupFile.length() == 0L) return@withContext false
        restoreBytesToUri(contentUri, backupFile)
    }

    private fun restoreBytesToUri(contentUri: Uri, backupFile: File): Boolean {
        return try {
            val bytes = backupFile.readBytes()
            context.contentResolver.openOutputStream(contentUri, "wt")?.use { out ->
                out.write(bytes)
                out.flush()
            } != null
        } catch (_: Throwable) {
            false
        }
    }

    companion object {
        /**
         * Pure binary MP3 ID3v2.3 tag writer.
         * Strips any existing ID3v2 header at offset 0 and prepends a fresh ID3v2.3 header,
         * preserving all MPEG audio frames untouched.
         */
        fun writeId3v2Tags(mp3Bytes: ByteArray, metadata: EditableMetadata): ByteArray {
            val audioStart = findMp3AudioStartOffset(mp3Bytes)
            val framesOut = ByteArrayOutputStream()

            metadata.title?.takeIf { it.isNotBlank() }?.let { framesOut.write(buildId3TextFrame("TIT2", it)) }
            metadata.artist?.takeIf { it.isNotBlank() }?.let { framesOut.write(buildId3TextFrame("TPE1", it)) }
            metadata.album?.takeIf { it.isNotBlank() }?.let { framesOut.write(buildId3TextFrame("TALB", it)) }
            metadata.albumArtist?.takeIf { it.isNotBlank() }?.let { framesOut.write(buildId3TextFrame("TPE2", it)) }
            metadata.genre?.takeIf { it.isNotBlank() }?.let { framesOut.write(buildId3TextFrame("TCON", it)) }
            metadata.year?.takeIf { it > 0 }?.let { framesOut.write(buildId3TextFrame("TYER", it.toString())) }
            metadata.trackNumber?.takeIf { it > 0 }?.let { framesOut.write(buildId3TextFrame("TRCK", it.toString())) }
            metadata.discNumber?.takeIf { it > 0 }?.let { framesOut.write(buildId3TextFrame("TPOS", it.toString())) }
            metadata.composer?.takeIf { it.isNotBlank() }?.let { framesOut.write(buildId3TextFrame("TCOM", it)) }

            val coverBytes = metadata.coverImageBytes
            if (coverBytes != null && coverBytes.isNotEmpty()) {
                framesOut.write(buildId3ApicFrame(coverBytes, metadata.coverMimeType))
            }

            val framesBytes = framesOut.toByteArray()
            val header = ByteArray(10)
            header[0] = 'I'.code.toByte()
            header[1] = 'D'.code.toByte()
            header[2] = '3'.code.toByte()
            header[3] = 3 // ID3v2.3
            header[4] = 0
            header[5] = 0
            encodeSynchsafeInt(framesBytes.size, header, 6)

            val result = ByteArrayOutputStream(header.size + framesBytes.size + (mp3Bytes.size - audioStart))
            result.write(header)
            result.write(framesBytes)
            result.write(mp3Bytes, audioStart, mp3Bytes.size - audioStart)
            return result.toByteArray()
        }

        /**
         * Pure binary FLAC metadata writer.
         * Preserves STREAMINFO and non-comment/non-picture blocks, replaces VORBIS_COMMENT (type 4),
         * optionally replaces PICTURE (type 6) when cover bytes are supplied, and preserves all audio frames.
         */
        fun writeFlacTags(flacBytes: ByteArray, metadata: EditableMetadata): ByteArray {
            require(
                flacBytes.size >= 42 &&
                    flacBytes[0] == 'f'.code.toByte() &&
                    flacBytes[1] == 'L'.code.toByte() &&
                    flacBytes[2] == 'a'.code.toByte() &&
                    flacBytes[3] == 'C'.code.toByte()
            ) { "Arquivo não possui cabeçalho fLaC válido." }

            val preservedBlocks = mutableListOf<Pair<Int, ByteArray>>()
            var offset = 4
            var isLast = false
            val replacePicture = metadata.coverImageBytes != null && metadata.coverImageBytes.isNotEmpty()

            while (!isLast && offset + 4 <= flacBytes.size) {
                val headerByte = flacBytes[offset].toInt() and 0xFF
                isLast = (headerByte and 0x80) != 0
                val blockType = headerByte and 0x7F
                val blockLength = ((flacBytes[offset + 1].toInt() and 0xFF) shl 16) or
                    ((flacBytes[offset + 2].toInt() and 0xFF) shl 8) or
                    (flacBytes[offset + 3].toInt() and 0xFF)
                offset += 4
                if (offset + blockLength > flacBytes.size) {
                    throw IllegalArgumentException("Bloco de metadados FLAC truncado.")
                }
                val payload = flacBytes.copyOfRange(offset, offset + blockLength)
                offset += blockLength

                val skip = blockType == 4 || (blockType == 6 && replacePicture)
                if (!skip) {
                    preservedBlocks.add(blockType to payload)
                }
            }

            val audioFramesStart = offset
            val newBlocks = mutableListOf<Pair<Int, ByteArray>>()
            newBlocks.addAll(preservedBlocks)
            newBlocks.add(4 to buildVorbisCommentBlock(metadata))
            if (replacePicture) {
                newBlocks.add(6 to buildFlacPictureBlock(metadata.coverImageBytes!!, metadata.coverMimeType))
            }

            val out = ByteArrayOutputStream(flacBytes.size + 4096)
            out.write("fLaC".toByteArray(Charsets.US_ASCII))
            newBlocks.forEachIndexed { index, (type, payload) ->
                val lastFlag = if (index == newBlocks.lastIndex) 0x80 else 0x00
                out.write(lastFlag or (type and 0x7F))
                out.write((payload.size shr 16) and 0xFF)
                out.write((payload.size shr 8) and 0xFF)
                out.write(payload.size and 0xFF)
                out.write(payload)
            }
            out.write(flacBytes, audioFramesStart, flacBytes.size - audioFramesStart)
            return out.toByteArray()
        }

        fun verifyAudioIntegrity(bytes: ByteArray, format: AudioFormatSupport): Boolean {
            if (bytes.size < 64) return false
            return when (format) {
                AudioFormatSupport.MP3 -> bytes[0] == 'I'.code.toByte() && bytes[1] == 'D'.code.toByte() && bytes[2] == '3'.code.toByte()
                AudioFormatSupport.FLAC -> bytes[0] == 'f'.code.toByte() && bytes[1] == 'L'.code.toByte() && bytes[2] == 'a'.code.toByte() && bytes[3] == 'C'.code.toByte()
                else -> true
            }
        }

        private fun findMp3AudioStartOffset(bytes: ByteArray): Int {
            if (bytes.size >= 10 &&
                bytes[0] == 'I'.code.toByte() &&
                bytes[1] == 'D'.code.toByte() &&
                bytes[2] == '3'.code.toByte()
            ) {
                val tagSize = ((bytes[6].toInt() and 0x7F) shl 21) or
                    ((bytes[7].toInt() and 0x7F) shl 14) or
                    ((bytes[8].toInt() and 0x7F) shl 7) or
                    (bytes[9].toInt() and 0x7F)
                val totalHeader = 10 + tagSize
                if (totalHeader in 10..bytes.size) return totalHeader
            }
            return 0
        }

        private fun encodeSynchsafeInt(value: Int, dest: ByteArray, offset: Int) {
            dest[offset] = ((value shr 21) and 0x7F).toByte()
            dest[offset + 1] = ((value shr 14) and 0x7F).toByte()
            dest[offset + 2] = ((value shr 7) and 0x7F).toByte()
            dest[offset + 3] = (value and 0x7F).toByte()
        }

        private fun buildId3TextFrame(frameId: String, text: String): ByteArray {
            // ID3v2.3 UTF-16 with BOM (encoding = 1) for universal Android/Windows/macOS compatibility
            val utf16Bytes = text.toByteArray(Charsets.UTF_16)
            val payloadSize = 1 + utf16Bytes.size
            val out = ByteArrayOutputStream(10 + payloadSize)
            out.write(frameId.toByteArray(Charsets.US_ASCII))
            out.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(payloadSize).array())
            out.write(0) // flags
            out.write(0)
            out.write(1) // UTF-16 with BOM
            out.write(utf16Bytes)
            return out.toByteArray()
        }

        private fun buildId3ApicFrame(imageBytes: ByteArray, mimeType: String): ByteArray {
            val mimeBytes = mimeType.toByteArray(Charsets.ISO_8859_1)
            val payload = ByteArrayOutputStream(mimeBytes.size + imageBytes.size + 4)
            payload.write(0) // ISO-8859-1 encoding
            payload.write(mimeBytes)
            payload.write(0) // null terminator
            payload.write(3) // Picture type: Cover (front)
            payload.write(0) // Empty description null terminator
            payload.write(imageBytes)
            val payloadBytes = payload.toByteArray()

            val frame = ByteArrayOutputStream(10 + payloadBytes.size)
            frame.write("APIC".toByteArray(Charsets.US_ASCII))
            frame.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(payloadBytes.size).array())
            frame.write(0)
            frame.write(0)
            frame.write(payloadBytes)
            return frame.toByteArray()
        }

        private fun buildVorbisCommentBlock(metadata: EditableMetadata): ByteArray {
            val vendor = "Lume Player V2".toByteArray(Charsets.UTF_8)
            val comments = buildList {
                metadata.title?.takeIf { it.isNotBlank() }?.let { add("TITLE=$it") }
                metadata.artist?.takeIf { it.isNotBlank() }?.let { add("ARTIST=$it") }
                metadata.album?.takeIf { it.isNotBlank() }?.let { add("ALBUM=$it") }
                metadata.albumArtist?.takeIf { it.isNotBlank() }?.let { add("ALBUMARTIST=$it") }
                metadata.genre?.takeIf { it.isNotBlank() }?.let { add("GENRE=$it") }
                metadata.year?.takeIf { it > 0 }?.let { add("DATE=$it") }
                metadata.trackNumber?.takeIf { it > 0 }?.let { add("TRACKNUMBER=$it") }
                metadata.discNumber?.takeIf { it > 0 }?.let { add("DISCNUMBER=$it") }
                metadata.composer?.takeIf { it.isNotBlank() }?.let { add("COMPOSER=$it") }
            }
            val out = ByteArrayOutputStream()
            out.write(intToLittleEndian(vendor.size))
            out.write(vendor)
            out.write(intToLittleEndian(comments.size))
            comments.forEach { entry ->
                val bytes = entry.toByteArray(Charsets.UTF_8)
                out.write(intToLittleEndian(bytes.size))
                out.write(bytes)
            }
            return out.toByteArray()
        }

        private fun buildFlacPictureBlock(imageBytes: ByteArray, mimeType: String): ByteArray {
            val mimeBytes = mimeType.toByteArray(Charsets.US_ASCII)
            val out = ByteArrayOutputStream(32 + mimeBytes.size + imageBytes.size)
            out.write(intToBigEndian(3)) // Front Cover
            out.write(intToBigEndian(mimeBytes.size))
            out.write(mimeBytes)
            out.write(intToBigEndian(0)) // Description length
            out.write(intToBigEndian(0)) // Width
            out.write(intToBigEndian(0)) // Height
            out.write(intToBigEndian(0)) // Color depth
            out.write(intToBigEndian(0)) // Indexed colors
            out.write(intToBigEndian(imageBytes.size))
            out.write(imageBytes)
            return out.toByteArray()
        }

        private fun intToLittleEndian(value: Int): ByteArray =
            ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()

        private fun intToBigEndian(value: Int): ByteArray =
            ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(value).array()
    }
}
