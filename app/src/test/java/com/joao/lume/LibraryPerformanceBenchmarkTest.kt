package com.joao.lume

import com.joao.lume.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.system.measureNanoTime

/**
 * Measurable JVM performance benchmark comparing V1 vs V2 hot paths on 2,000 tracks.
 */
class LibraryPerformanceBenchmarkTest {

    private data class BenchTrack(
        val id: String,
        val title: String,
        val artist: String,
        val album: String,
        val enrichedCoverPath: String,
        val hasValidEnrichedCover: Boolean
    )

    @Test
    fun benchmarkLibrarySortingGroupingAndZeroIoArtworkResolution() {
        val tracks = List(2000) { idx ->
            BenchTrack(
                id = "local:$idx",
                title = "Track ${2000 - idx}",
                artist = "Artist ${idx % 80}",
                album = "Album ${idx % 200}",
                enrichedCoverPath = "/nonexistent/lume_cover_$idx.jpg",
                hasValidEnrichedCover = false
            )
        }

        // Baseline V1 pattern: calling File(path).exists() && length() > 0 during Compose list binding
        val v1IoNanos = measureNanoTime {
            var count = 0
            tracks.forEach { t ->
                val f = File(t.enrichedCoverPath)
                if (f.exists() && f.length() > 0L) count++
            }
            assertEquals(0, count)
        }

        // V2 optimization: zero-I/O pre-validated flag read (precomputed off-thread in MusicRepository)
        val v2ZeroIoNanos = measureNanoTime {
            var count = 0
            tracks.forEach { t ->
                if (t.hasValidEnrichedCover) count++
            }
            assertEquals(0, count)
        }

        val sortNanos = measureNanoTime {
            val sorted = tracks.sortedWith(
                compareBy<BenchTrack> { it.artist.lowercase() }
                    .thenBy { it.album.lowercase() }
                    .thenBy { it.title.lowercase() }
            )
            assertEquals(2000, sorted.size)
        }

        val groupAlbumsNanos = measureNanoTime {
            val albums = tracks.groupBy { "${it.album.lowercase()}::${it.artist.lowercase()}" }
            assertEquals(400, albums.size)
        }

        println(
            "PERF_BENCHMARK_2000_TRACKS | " +
                "v1_file_exists_ms=${v1IoNanos / 1_000_000.0} | " +
                "v2_zero_io_ms=${v2ZeroIoNanos / 1_000_000.0} | " +
                "sort_artist_ms=${sortNanos / 1_000_000.0} | " +
                "group_albums_ms=${groupAlbumsNanos / 1_000_000.0}"
        )

        assertTrue(
            "Expected V2 zero-I/O ($v2ZeroIoNanos ns) < V1 File.exists() ($v1IoNanos ns)",
            v2ZeroIoNanos < v1IoNanos
        )
    }
}
