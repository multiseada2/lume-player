package dev.lelonio.square.playback

/** Perfetto records monotonic timestamps. Acknowledgement is not an audio sample. */
internal fun playbackMark(stage: String) {
    if (android.os.Build.VERSION.SDK_INT >= 29 && android.os.Trace.isEnabled()) {
        android.os.Trace.beginSection("Lume/$stage")
        android.os.Trace.endSection()
    }
}
