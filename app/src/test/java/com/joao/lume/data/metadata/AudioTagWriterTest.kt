package com.joao.lume.data.metadata

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class AudioTagWriterTest {

    @Test
    fun writeId3v2Tags_preservesMpegAudioPayloadAndWritesFrames() {
        val fakeMpegAudio = ByteArray(512) { (it % 251).toByte() }
        // Start with valid MPEG frame sync bytes
        fakeMpegAudio[0] = 0xFF.toByte()
        fakeMpegAudio[1] = 0xFB.toByte()

        val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4)
        val metadata = EditableMetadata(
            title = "Midnight City",
            artist = "M83",
            album = "Hurry Up, We're Dreaming",
            albumArtist = "M83",
            genre = "Synthpop",
            year = 2011,
            trackNumber = 2,
            discNumber = 1,
            composer = "Anthony Gonzalez",
            coverImageBytes = fakeJpeg,
            coverMimeType = "image/jpeg"
        )

        val written = AudioTagWriter.writeId3v2Tags(fakeMpegAudio, metadata)

        assertTrue(AudioTagWriter.verifyAudioIntegrity(written, AudioFormatSupport.MP3))
        assertEquals('I'.code.toByte(), written[0])
        assertEquals('D'.code.toByte(), written[1])
        assertEquals('3'.code.toByte(), written[2])

        // Re-writing a second time should strip previous ID3 header and keep exact same audio tail
        val rewritten = AudioTagWriter.writeId3v2Tags(written, metadata.copy(title = "Outro"))
        assertTrue(AudioTagWriter.verifyAudioIntegrity(rewritten, AudioFormatSupport.MP3))

        val tailFromFirst = written.copyOfRange(written.size - fakeMpegAudio.size, written.size)
        val tailFromSecond = rewritten.copyOfRange(rewritten.size - fakeMpegAudio.size, rewritten.size)
        assertArrayEquals(fakeMpegAudio, tailFromFirst)
        assertArrayEquals(fakeMpegAudio, tailFromSecond)
    }

    @Test
    fun writeFlacTags_preservesStreamInfoAndAudioFrames() {
        val out = ByteArrayOutputStream()
        out.write("fLaC".toByteArray(Charsets.US_ASCII))
        // STREAMINFO block (type 0, last=1, length=34)
        out.write(0x80)
        out.write(0)
        out.write(0)
        out.write(34)
        val streamInfo = ByteArray(34) { (it + 1).toByte() }
        out.write(streamInfo)
        val audioPayload = ByteArray(256) { (255 - it).toByte() }
        out.write(audioPayload)

        val originalFlac = out.toByteArray()
        val metadata = EditableMetadata(
            title = "Nude",
            artist = "Radiohead",
            album = "In Rainbows",
            year = 2007,
            trackNumber = 3,
            genre = "Alternative"
        )

        val updated = AudioTagWriter.writeFlacTags(originalFlac, metadata)

        assertTrue(AudioTagWriter.verifyAudioIntegrity(updated, AudioFormatSupport.FLAC))
        // Audio frames at end must be untouched byte-for-byte
        val tail = updated.copyOfRange(updated.size - audioPayload.size, updated.size)
        assertArrayEquals(audioPayload, tail)

        // Vorbis comment text must be present in metadata block
        val text = String(updated, Charsets.UTF_8)
        assertTrue(text.contains("TITLE=Nude"))
        assertTrue(text.contains("ARTIST=Radiohead"))
        assertTrue(text.contains("ALBUM=In Rainbows"))
        assertTrue(text.contains("DATE=2007"))
    }

    @Test
    fun formatSupport_distinguishesDirectWriteFormats() {
        assertTrue(AudioFormatSupport.MP3.supportsDirectWrite)
        assertTrue(AudioFormatSupport.FLAC.supportsDirectWrite)
        assertFalse(AudioFormatSupport.M4A.supportsDirectWrite)
        assertFalse(AudioFormatSupport.UNSUPPORTED.supportsDirectWrite)
    }
}
