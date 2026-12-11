package com.sojib.dtube

import com.sojib.dtube.database.DownloadMediaType
import com.sojib.dtube.utils.FormatUtils
import com.sojib.dtube.utils.NetworkUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

class DTubeCoreTest {

    @Test
    fun `format utils formats bytes speed and duration accurately`() {
        assertEquals("0 B", FormatUtils.formatBytes(0L))
        assertEquals("1.0 MB", FormatUtils.formatBytes(1024L * 1024L))
        assertEquals("2.0 MB/s", FormatUtils.formatSpeed(2L * 1024L * 1024L))
        assertEquals("1:05", FormatUtils.formatDuration(65_000L))
        assertEquals("1:01:01", FormatUtils.formatDuration(3_661_000L))
    }

    @Test
    fun `network utils validates http urls and normalizes searches`() {
        assertTrue(NetworkUtils.isValidHttpUrl("https://example.com/video.mp4"))
        assertTrue(NetworkUtils.isValidHttpUrl("http://cdn.example.org/audio.mp3?token=1"))
        assertFalse(NetworkUtils.isValidHttpUrl("ftp://example.com/file"))
        assertFalse(NetworkUtils.isValidHttpUrl("not a url"))
        assertEquals(
            "https://duckduckgo.com/?q=kotlin%20compose",
            NetworkUtils.normalizeUrlOrSearch("kotlin compose")
        )
        assertEquals("https://example.org", NetworkUtils.normalizeUrlOrSearch("example.org"))
    }

    @Test
    fun `mime type detection recognizes common video and audio formats`() {
        assertEquals("video/mp4", NetworkUtils.guessMimeType("https://cdn.example.com/clip.mp4?v=2"))
        assertEquals("video/webm", NetworkUtils.guessMimeType("movie.webm"))
        assertEquals("audio/mpeg", NetworkUtils.guessMimeType("song.mp3"))
        assertEquals("audio/mp4", NetworkUtils.guessMimeType("track.m4a"))
        assertEquals("audio/flac", NetworkUtils.guessMimeType("lossless.flac"))
    }

    @Test
    fun `filename sanitizer strips unsafe characters and query params`() {
        val cleaned = FormatUtils.sanitizeFileName("https://example.com/path/my:video*file.mp4?token=abc")
        assertEquals("my_video_file.mp4", cleaned)
    }

    @Test
    fun `restricted host parsing identifies protected domains cleanly`() {
        val restrictedHosts = setOf("youtube.com", "youtu.be", "instagram.com", "facebook.com", "tiktok.com")
        val ytHost = URI("https://www.youtube.com/watch?v=123").host?.lowercase()?.removePrefix("www.")
        assertTrue(ytHost in restrictedHosts)
        val okHost = URI("https://archive.org/download/sample.mp4").host?.lowercase()?.removePrefix("www.")
        assertFalse(okHost in restrictedHosts)
        assertEquals(DownloadMediaType.VIDEO, DownloadMediaType.valueOf("VIDEO"))
    }
}
