package com.hinnka.mycamera.camera

import android.content.Context
import com.hinnka.mycamera.utils.PLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight local Wi-Fi HTTP remote shutter server (`http://<phone-ip>:8088`).
 * Lets you trigger photo shutter or start/stop video from any laptop or second phone browser.
 */
class RemoteShutterServer(
    private val port: Int = 8088,
    private val onTriggerShutter: () -> Unit,
    private val onToggleVideo: () -> Unit,
    private val statusProvider: () -> String,
) {
    data class RemoteState(
        val running: Boolean = false,
        val url: String? = null,
        val lastCommand: String? = null,
    )

    private val _state = MutableStateFlow(RemoteState())
    val state: StateFlow<RemoteState> = _state.asStateFlow()

    private val runningFlag = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var executor = Executors.newCachedThreadPool()
    @Volatile
    private var latestJpegFrame: ByteArray? = null

    fun updatePreviewFrame(jpegBytes: ByteArray) {
        latestJpegFrame = jpegBytes
    }

    fun start(context: Context) {
        if (!runningFlag.compareAndSet(false, true)) return
        val ip = findLocalIpv4() ?: "127.0.0.1"
        val url = "http://$ip:$port"
        _state.value = RemoteState(running = true, url = url, lastCommand = "Ready")
        if (executor.isShutdown) executor = Executors.newCachedThreadPool()
        executor.execute {
            try {
                val ss = ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(port))
                }
                serverSocket = ss
                PLog.i(TAG, "Remote shutter server listening at $url")
                while (runningFlag.get()) {
                    val client = ss.accept()
                    executor.execute { handleClient(client) }
                }
            } catch (e: Exception) {
                if (runningFlag.get()) {
                    PLog.w(TAG, "Remote server stopped: ${e.message}")
                }
            } finally {
                stop()
            }
        }
    }

    fun stop() {
        if (!runningFlag.compareAndSet(true, false)) {
            _state.value = RemoteState(running = false)
            return
        }
        runCatching { serverSocket?.close() }
        serverSocket = null
        latestJpegFrame = null
        _state.value = RemoteState(running = false)
        PLog.i(TAG, "Remote shutter server stopped")
    }

    fun destroy() {
        stop()
        runCatching { executor.shutdownNow() }
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            val reader = BufferedReader(InputStreamReader(s.getInputStream()))
            val reqLine = reader.readLine() ?: return
            val path = reqLine.split(" ").getOrNull(1) ?: "/"
            if (path.startsWith("/stream")) {
                serveMjpegStream(s)
                return
            }
            val (contentType, body) = when {
                path.startsWith("/shutter") -> {
                    onTriggerShutter()
                    _state.value = _state.value.copy(lastCommand = "Shutter triggered")
                    "application/json" to """{"ok":true,"action":"shutter"}"""
                }
                path.startsWith("/video") -> {
                    onToggleVideo()
                    _state.value = _state.value.copy(lastCommand = "Video toggled")
                    "application/json" to """{"ok":true,"action":"video"}"""
                }
                path.startsWith("/status") -> {
                    "application/json" to """{"ok":true,"status":"${statusProvider().replace("\"", "'")}"}"""
                }
                else -> "text/html; charset=utf-8" to buildHtmlPage(statusProvider())
            }
            val bytes = body.toByteArray(Charsets.UTF_8)
            val resp = buildString {
                append("HTTP/1.1 200 OK\r\n")
                append("Content-Type: $contentType\r\n")
                append("Content-Length: ${bytes.size}\r\n")
                append("Connection: close\r\n\r\n")
            }.toByteArray(Charsets.UTF_8)
            s.getOutputStream().apply {
                write(resp)
                write(bytes)
                flush()
            }
        }
    }

    private fun escapeHtml(raw: String): String =
        raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")

    private fun buildHtmlPage(status: String): String {
        val safeStatus = escapeHtml(status)
        return """
        <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>Scam Remote Shutter</title>
        <style>
          body{margin:0;background:#0d0f14;color:#f5f7fa;font-family:system-ui,sans-serif;display:flex;flex-direction:column;align-items:center;justify-content:center;min-height:100vh;gap:14px;padding:18px;}
          h1{font-size:19px;margin:0;letter-spacing:.5px;}
          #st{color:#9ca8b8;font-size:13px;}
          img{max-width:340px;width:100%;border-radius:12px;border:1px solid #2b3038;background:#000;}
          button{width:240px;padding:16px;border-radius:16px;border:none;font-size:16px;font-weight:700;cursor:pointer;}
          .sh{background:#ff4d36;color:#fff;}
          .vd{background:#1f2937;color:#7be495;border:1px solid #374151;}
        </style></head><body>
          <h1>SCAM REMOTE SHUTTER</h1>
          <img src="/stream" alt="Live View (starts when frames arrive)" />
          <div id="st">$safeStatus</div>
          <button class="sh" onclick="send('/shutter')">TAKE PHOTO</button>
          <button class="vd" onclick="send('/video')">START / STOP VIDEO</button>
          <script>
            async function send(p){
              const r = await fetch(p,{method:'POST'});
              document.getElementById('st').textContent = 'Sent: ' + p + ' (' + r.status + ')';
            }
          </script>
        </body></html>
    """.trimIndent()
    }

    private fun serveMjpegStream(socket: Socket) {
        runCatching {
            val out = socket.getOutputStream()
            val header = (
                "HTTP/1.1 200 OK\r\n" +
                    "Content-Type: multipart/x-mixed-replace; boundary=frame\r\n" +
                    "Cache-Control: no-cache\r\n" +
                    "Connection: close\r\n\r\n"
                ).toByteArray(Charsets.UTF_8)
            out.write(header)
            out.flush()
            while (runningFlag.get() && !socket.isClosed) {
                val frame = latestJpegFrame
                if (frame != null && frame.isNotEmpty()) {
                    val partHeader = (
                        "--frame\r\nContent-Type: image/jpeg\r\nContent-Length: ${frame.size}\r\n\r\n"
                        ).toByteArray(Charsets.UTF_8)
                    out.write(partHeader)
                    out.write(frame)
                    out.write("\r\n".toByteArray(Charsets.UTF_8))
                    out.flush()
                }
                Thread.sleep(160L)
            }
        }
    }

    private fun findLocalIpv4(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList()
            ?.filter { it.isUp && !it.isLoopback }
            ?.flatMap { it.inetAddresses.toList() }
            ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
            ?.hostAddress
    }.getOrNull()

    companion object {
        private const val TAG = "RemoteShutter"
    }
}
