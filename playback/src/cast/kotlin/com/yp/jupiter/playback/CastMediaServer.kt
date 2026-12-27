package com.yp.jupiter.playback

import android.content.Context
import androidx.core.net.toUri
import android.provider.OpenableColumns
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** A single Cast session. Only the selected receiver can fetch the current opaque URLs. */
internal class CastMediaServer(
    private val receiver: InetAddress,
    local: InetAddress,
    private val open: (String) -> Pair<Long, InputStream>,
) : Closeable {
    constructor(context: Context, receiver: InetAddress) : this(
        receiver, lanRoute(receiver), contentOpener(context.applicationContext),
    )

    private class Item(val path: String, val uri: String, val mime: String, val art: ByteArray?)
    @Volatile private var current: Item? = null
    private val clients = ConcurrentHashMap.newKeySet<Socket>()
    private val workers = ThreadPoolExecutor(0, 4, 15L, TimeUnit.SECONDS, SynchronousQueue())
    private val server = ServerSocket(0, 4, local)
    private val base = "http://" + (if (local.address.size == 16) "[${local.hostAddress}]" else local.hostAddress) +
        ":${server.localPort}"

    private val listener: Thread

    init {
        listener = thread(name = "JupiterCast", isDaemon = true) {
            try {
                while (!server.isClosed) {
                    val socket = server.accept()
                    if (socket.inetAddress != receiver) {
                        socket.close()
                        continue
                    }
                    clients.add(socket)
                    try {
                        workers.execute {
                            try {
                                socket.use { serve(it) }
                            } catch (_: IOException) {
                                // The receiver cancels previous reads when seeking or changing tracks.
                            } finally {
                                clients.remove(socket)
                            }
                        }
                    } catch (_: RejectedExecutionException) {
                        clients.remove(socket)
                        socket.close()
                    }
                }
            } catch (_: IOException) {
                // Closing the listener interrupts accept().
            } finally {
                close()
            }
        }
    }

    // close() runs on the playback thread. Only tests wait for accept() and workers to exit.
    internal fun awaitShutdown(timeoutMs: Long): Boolean {
        require(timeoutMs > 0)
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        listener.join(timeoutMs)
        return server.isClosed && !listener.isAlive &&
            workers.awaitTermination(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)
    }

    @Synchronized
    fun publish(uri: String, mime: String, artwork: ByteArray? = null): String {
        check(!server.isClosed)
        require(uri.startsWith("content://"))
        val type = mime.substringBefore(';').trim().takeIf { MIME.matches(it) } ?: "application/octet-stream"
        val item = Item("/${UUID.randomUUID()}", uri, type, artwork)
        revoke()
        current = item
        return base + item.path
    }

    @Synchronized
    fun revoke() {
        if (current == null) return
        current = null
        // A receiver may stop reading without closing. Unblock writes before the next load.
        clients.forEach { runCatching { it.close() } }
    }

    fun artworkUrl(): String? = current?.takeIf { it.art != null }?.let { base + it.path + "/art" }

    @Synchronized
    override fun close() {
        current = null
        workers.shutdownNow()
        runCatching { server.close() }
        clients.forEach { runCatching { it.close() } }
    }

    private fun serve(socket: Socket) {
        socket.soTimeout = 5_000
        val input = socket.getInputStream().buffered()
        val header = StringBuilder()
        while (!header.endsWith("\r\n\r\n")) {
            val byte = input.read()
            if (byte == -1 || header.length >= 16_384) return
            header.append(byte.toChar())
        }
        val lines = header.toString().split("\r\n")
        val request = lines.first().split(' ')
        val output = socket.getOutputStream()
        fun reply(status: String, length: Long = 0L, extra: String = "") {
            val headers = "HTTP/1.1 $status\r\nConnection: close\r\nCache-Control: no-store\r\n" +
                "Access-Control-Allow-Origin: *\r\nAccess-Control-Allow-Methods: GET, HEAD, OPTIONS\r\n" +
                "Access-Control-Allow-Headers: Range, Content-Type\r\nAccess-Control-Allow-Private-Network: true\r\n" +
                "Access-Control-Expose-Headers: Accept-Ranges, Content-Range, Content-Length\r\n" +
                (if (length >= 0) "Content-Length: $length\r\n" else "") + extra + "\r\n"
            output.write(headers.toByteArray(Charsets.US_ASCII))
        }
        if (request.size != 3) return reply("400 Bad Request")
        val item = current ?: return reply("404 Not Found")
        val art = when (request[1]) {
            item.path -> null
            item.path + "/art" -> item.art ?: return reply("404 Not Found")
            else -> return reply("404 Not Found")
        }
        when (request[0]) {
            "OPTIONS" -> return reply("204 No Content", -1)
            "GET", "HEAD" -> Unit
            else -> return reply("405 Method Not Allowed", extra = "Allow: GET, HEAD, OPTIONS\r\n")
        }
        val type = if (art == null) item.mime else if (art.firstOrNull() == 0x89.toByte()) "image/png" else "image/jpeg"
        val (size, stream) = try {
            if (art == null) open(item.uri) else art.size.toLong() to art.inputStream()
        } catch (_: Exception) {
            return reply("404 Not Found")
        }
        stream.use {
            val range = lines.firstOrNull { it.startsWith("Range:", ignoreCase = true) }?.substringAfter(':')?.trim()
            var headers = "Content-Type: $type\r\n"
            var length = size
            var status = "200 OK"
            if (size >= 0) {
                headers += "Accept-Ranges: bytes\r\n"
                if (range != null) {
                    val span = byteRange(range, size)
                        ?: return reply("416 Range Not Satisfiable", extra = "Content-Range: bytes */$size\r\n")
                    headers += "Content-Range: bytes ${span.first}-${span.last}/$size\r\n"
                    status = "206 Partial Content"
                    length = span.last - span.first + 1
                    if (request[0] == "GET" && !stream.seekForward(span.first)) return reply("404 Not Found")
                }
            }
            if (current !== item) return reply("404 Not Found")
            reply(status, length, headers)
            if (request[0] == "HEAD") return
            val buffer = ByteArray(64 * 1024)
            var left = if (length < 0) Long.MAX_VALUE else length
            while (left > 0 && current === item && !socket.isClosed) {
                val n = stream.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
                if (n < 0) break
                output.write(buffer, 0, n)
                left -= n
            }
        }
    }
}

private val MIME = Regex("(audio|application|video)/[a-zA-Z0-9.+_-]+")
private val RANGE = Regex("bytes=(\\d*)-(\\d*)", RegexOption.IGNORE_CASE)

private fun byteRange(header: String, size: Long): LongRange? {
    if (size <= 0) return null
    val (left, right) = RANGE.matchEntire(header)?.destructured ?: return null
    if (left.isEmpty()) {
        val count = right.toLongOrNull()?.takeIf { it > 0 } ?: return null
        return (size - count).coerceAtLeast(0) until size
    }
    val start = left.toLongOrNull() ?: return null
    val end = if (right.isEmpty()) size - 1 else right.toLongOrNull()?.coerceAtMost(size - 1) ?: return null
    return if (start <= end) start..end else null
}

private fun InputStream.seekForward(offset: Long): Boolean {
    var left = offset
    while (left > 0) {
        val skipped = try { skip(left) } catch (_: IOException) { 0L }
        if (skipped > 0) {
            left -= skipped
        } else {
            // A document provider can serve a pipe instead of a seekable descriptor.
            val buffer = ByteArray(8192)
            while (left > 0) {
                val n = read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
                if (n <= 0) return false
                left -= n
            }
        }
    }
    return true
}

private fun contentOpener(context: Context): (String) -> Pair<Long, InputStream> = { raw ->
    val resolver = context.contentResolver
    val uri = raw.toUri()
    val asset = resolver.openAssetFileDescriptor(uri, "r") ?: throw IOException()
    try {
        val size = asset.length.takeIf { it >= 0 } ?: runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
                if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null
            }
        }.getOrNull() ?: -1L
        size to asset.createInputStream() // Closing the stream also closes its descriptor.
    } catch (e: Exception) {
        asset.close()
        throw e
    }
}

private fun lanRoute(receiver: InetAddress): InetAddress {
    fun InetAddress.privateLan() = isSiteLocalAddress ||
        (address.size == 16 && (address[0].toInt() and 0xfe) == 0xfc)
    require(receiver.privateLan())
    return DatagramSocket().use {
        it.connect(receiver, 8009)
        it.localAddress.also { local -> require(local.privateLan()) }
    }
}
