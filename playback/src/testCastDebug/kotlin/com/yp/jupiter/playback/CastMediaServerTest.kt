package com.yp.jupiter.playback

import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CastMediaServerTest {
    private val local = InetAddress.getByName("127.0.0.1")
    private val uri = "content://media/external/audio/42"

    private fun fetch(url: String, range: String? = null, method: String = "GET"): String {
        val target = URI(url)
        return Socket().use { socket ->
            socket.soTimeout = 2500
            socket.connect(InetSocketAddress(local, target.port), 2500)
            val header = if (range != null) "Range: $range\r\n" else ""
            socket.getOutputStream().write(
                "$method ${target.path} HTTP/1.1\r\nHost: ${target.authority}\r\n$header\r\n".toByteArray(),
            )
            socket.getInputStream().bufferedReader().readText()
        }
    }

    @Test fun receiverSeeksWithBoundedOpenEndedAndSuffixRanges() {
        CastMediaServer(local, local) { 10L to "0123456789".byteInputStream() }.use { server ->
            val url = server.publish(uri, "audio/mpeg")
            val reply = fetch(url, "bytes=2-5")
            assertTrue(reply.startsWith("HTTP/1.1 206"))
            assertTrue(reply.contains("Content-Range: bytes 2-5/10"))
            assertTrue(reply.contains("Content-Length: 4"))
            assertEquals("2345", reply.substringAfter("\r\n\r\n"))
            assertTrue(fetch(url, "bytes=7-").endsWith("\r\n\r\n789"))
            assertTrue(fetch(url, "bytes=-3").endsWith("\r\n\r\n789"))
            assertTrue(fetch(url, "bytes=9-99").endsWith("\r\n\r\n9"))
            for (bad in listOf("bytes=10-", "bytes=5-3", "bytes=-0", "bytes=1-2,4-5", "bytes=-")) {
                val invalid = fetch(url, bad)
                assertTrue(invalid.startsWith("HTTP/1.1 416"))
                assertTrue(invalid.contains("Content-Range: bytes */10"))
            }
        }
    }

    @Test fun onlyCurrentTokenServesDataAndShutdownRevokesIt() {
        val server = CastMediaServer(local, local) { 5L to "audio".byteInputStream() }
        val url = server.use {
            val old = it.publish(uri, "audio/mpeg", "image".toByteArray())
            val art = requireNotNull(it.artworkUrl())
            assertFalse(old.contains(uri))
            assertTrue(fetch(art).endsWith("\r\n\r\nimage"))
            val current = it.publish(uri, "audio/mpeg")
            assertNull(it.artworkUrl())
            assertTrue(fetch(old).startsWith("HTTP/1.1 404"))
            assertTrue(fetch(art).startsWith("HTTP/1.1 404"))
            assertTrue(fetch(current, method = "POST").startsWith("HTTP/1.1 405"))
            assertTrue(fetch(current, method = "OPTIONS").contains("Access-Control-Allow-Origin: *"))
            val head = fetch(current, method = "HEAD")
            assertTrue(head.contains("Content-Length: 5"))
            assertTrue(head.endsWith("\r\n\r\n"))
            assertTrue(fetch(current).endsWith("\r\n\r\naudio"))
            assertThrows(IllegalArgumentException::class.java) { it.publish("file:///etc/passwd", "audio/mpeg") }
            it.publish(uri, "audio/mpeg", "cover".toByteArray()).also { requireNotNull(server.artworkUrl()) }
        }
        assertNull(server.artworkUrl())
        assertThrows(IllegalStateException::class.java) { server.publish(uri, "audio/mpeg") }
        assertTrue("Cast listener or workers did not exit", server.awaitShutdown(2500))
        // A blocked accept can keep the native listener alive briefly after close on Linux.
        // Check connection refusal specifically. A read timeout must not count as shutdown.
        Socket().use { socket ->
            assertThrows(ConnectException::class.java) {
                socket.connect(InetSocketAddress(local, URI(url).port), 2500)
            }
        }
    }

    @Test fun unrelatedHostCannotOpenMedia() {
        CastMediaServer(InetAddress.getByName("127.0.0.2"), local) { error("Unexpected media read") }.use {
            val url = it.publish(uri, "audio/mpeg")
            val response = try { fetch(url) } catch (_: IOException) { "" }
            assertEquals("", response)
        }
    }

    @Test fun providerPipeCanStreamWithoutSizeOrNativeSeek() {
        CastMediaServer(local, local) { raw ->
            val stream = object : ByteArrayInputStream("01234".toByteArray()) {
                override fun skip(n: Long): Long = throw IOException("nonseekable")
            }
            (if (raw == uri) 5L else -1L) to stream
        }.use {
            assertTrue(fetch(it.publish(uri, "audio/flac"), "bytes=2-").endsWith("\r\n\r\n234"))
            val reply = fetch(it.publish("$uri/unknown", "audio/flac"), "bytes=2-")
            assertTrue(reply.startsWith("HTTP/1.1 200"))
            assertFalse(reply.contains("\r\nContent-Length:"))
            assertTrue(reply.endsWith("\r\n\r\n01234"))
        }
    }
}
