package app.mybox.vpn

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * A tiny HTTP GET that goes through the local SOCKS5 inbound with username/password login
 * (RFC 1929). Written by hand instead of using java.net.Proxy so it does not depend on the
 * process-wide Authenticator.
 */
object SocksHttp {
    fun get(
        proxyPort: Int, user: String, pass: String,
        host: String, tls: Boolean, path: String, timeoutMs: Int = 8000,
    ): String {
        val raw = Socket()
        var ssl: SSLSocket? = null
        try {
            raw.connect(InetSocketAddress("127.0.0.1", proxyPort), timeoutMs)
            raw.soTimeout = timeoutMs
            val out = raw.getOutputStream()
            val inp = DataInputStream(raw.getInputStream())

            // 1. offer "username/password" as the only login method
            out.write(byteArrayOf(5, 1, 2)); out.flush()
            val method = ByteArray(2).also { inp.readFully(it) }
            require(method[0] == 5.toByte() && method[1] == 2.toByte()) { "SOCKS login method rejected" }

            // 2. log in
            val u = user.toByteArray()
            val p = pass.toByteArray()
            require(u.size <= 255 && p.size <= 255) { "SOCKS credentials too long" }
            out.write(byteArrayOf(1, u.size.toByte()) + u + byteArrayOf(p.size.toByte()) + p); out.flush()
            val auth = ByteArray(2).also { inp.readFully(it) }
            require(auth[1] == 0.toByte()) { "SOCKS login failed" }

            // 3. ask the proxy to connect to the target by name
            val port = if (tls) 443 else 80
            val h = host.toByteArray()
            require(h.size <= 255) { "Host too long" }
            out.write(
                byteArrayOf(5, 1, 0, 3, h.size.toByte()) + h +
                    byteArrayOf((port shr 8).toByte(), port.toByte()),
            )
            out.flush()
            val reply = ByteArray(4).also { inp.readFully(it) }
            require(reply[1] == 0.toByte()) { "SOCKS connect failed (code ${reply[1]})" }
            val skip = when (reply[3].toInt()) {
                1 -> 4 + 2
                4 -> 16 + 2
                3 -> inp.readUnsignedByte() + 2
                else -> error("Unexpected SOCKS reply")
            }
            inp.readFully(ByteArray(skip))

            // 4. the tunnel is open: speak HTTP (over TLS when asked) on the same socket
            val sock: Socket = if (tls) {
                val tlsSock = (SSLSocketFactory.getDefault() as SSLSocketFactory)
                    .createSocket(raw, host, port, true) as SSLSocket
                ssl = tlsSock
                tlsSock.soTimeout = timeoutMs
                tlsSock.startHandshake()
                require(HttpsURLConnection.getDefaultHostnameVerifier().verify(host, tlsSock.session)) {
                    "Certificate does not match $host"
                }
                tlsSock
            } else {
                raw
            }
            sock.getOutputStream().apply {
                write(
                    ("GET $path HTTP/1.0\r\nHost: $host\r\nUser-Agent: MyV2Box\r\n" +
                        "Accept: application/json\r\nConnection: close\r\n\r\n").toByteArray(),
                )
                flush()
            }
            val maxBytes = 1024 * 1024
            val buf = ByteArray(8192)
            val baos = ByteArrayOutputStream()
            val respStream = sock.getInputStream()
            while (true) {
                val n = respStream.read(buf)
                if (n < 0) break
                require(baos.size() + n <= maxBytes) { "HTTP reply too large" }
                baos.write(buf, 0, n)
            }
            val response = baos.toString(Charsets.UTF_8.name())
            require(response.startsWith("HTTP/") && " 200" in response.substringBefore("\r\n")) {
                "Unexpected HTTP reply"
            }
            return response.substringAfter("\r\n\r\n")
        } finally {
            runCatching { ssl?.close() }
            runCatching { raw.close() }
        }
    }
}
