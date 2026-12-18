package app.mybox.core

import android.content.Context
import java.io.BufferedInputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.net.InetAddress

/**
 * Minimal protobuf reader for Xray's geoip.dat / geosite.dat, so the lists can be shown in the app.
 *
 *   GeoIPList   { repeated GeoIP   entry = 1 }  GeoIP   { string country_code = 1; repeated CIDR   cidr   = 2 }
 *   GeoSiteList { repeated GeoSite entry = 1 }  GeoSite { string country_code = 1; repeated Domain domain = 2 }
 *   CIDR { bytes ip = 1; uint32 prefix = 2 }    Domain { Type type = 1; string value = 2; ... }
 */
object GeoReader {
    enum class Kind(val file: String) { IP("geoip.dat"), SITE("geosite.dat") }

    private const val MAX_ENTRY_BYTES = 32 * 1024 * 1024

    /** Returns the entries of list [code] (case-insensitive), or null when the list does not exist. */
    fun read(ctx: Context, kind: Kind, code: String): List<String>? {
        GeoFiles.ensure(ctx)
        BufferedInputStream(File(ctx.filesDir, kind.file).inputStream(), 64 * 1024).use { inp ->
            while (true) {
                val tagLong = readStreamVarintOrEof(inp)
                if (tagLong < 0) break
                val tag = tagLong.toInt()
                val wire = tag and 7
                if (tag ushr 3 == 1 && wire == 2) {
                    val lenLong = readStreamVarint(inp)
                    require(lenLong in 0..MAX_ENTRY_BYTES) { "Invalid protobuf length: $lenLong" }
                    val len = lenLong.toInt()
                    val entryBytes = readExact(inp, len)
                    if (countryCode(entryBytes, 0, entryBytes.size).equals(code, ignoreCase = true)) {
                        return if (kind == Kind.IP) {
                            parseIps(entryBytes, 0, entryBytes.size)
                        } else {
                            parseSites(entryBytes, 0, entryBytes.size)
                        }
                    }
                } else {
                    skipStreamWire(inp, wire)
                }
            }
        }
        return null
    }

    private fun readStreamVarintOrEof(inp: InputStream): Long {
        val first = inp.read()
        if (first < 0) return -1L
        var result = (first and 0x7f).toLong()
        if (first and 0x80 == 0) return result
        var shift = 7
        while (shift < 64) {
            val b = inp.read()
            if (b < 0) throw EOFException("Truncated varint")
            result = result or ((b and 0x7f).toLong() shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
        }
        error("Malformed varint")
    }

    private fun readStreamVarint(inp: InputStream): Long {
        val v = readStreamVarintOrEof(inp)
        if (v < 0) throw EOFException("Unexpected end of stream")
        return v
    }

    private fun skipStreamWire(inp: InputStream, wire: Int) {
        when (wire) {
            0 -> readStreamVarint(inp)
            1 -> skipExact(inp, 8)
            2 -> {
                val len = readStreamVarint(inp)
                require(len >= 0) { "Negative protobuf length: $len" }
                skipExact(inp, len)
            }
            5 -> skipExact(inp, 4)
            else -> error("Unsupported protobuf wire type $wire")
        }
    }

    private fun skipExact(inp: InputStream, count: Long) {
        var remaining = count
        while (remaining > 0) {
            val skipped = inp.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else {
                if (inp.read() < 0) throw EOFException("Unexpected end of stream")
                remaining--
            }
        }
    }

    private fun readExact(inp: InputStream, len: Int): ByteArray {
        val buf = ByteArray(len)
        var off = 0
        while (off < len) {
            val n = inp.read(buf, off, len - off)
            if (n < 0) throw EOFException("Unexpected end of stream")
            off += n
        }
        return buf
    }

    private fun countryCode(data: ByteArray, start: Int, end: Int): String {
        val p = Pb(data, start, end)
        while (p.hasMore()) {
            val tag = p.varint().toInt()
            val wire = tag and 7
            if (tag ushr 3 == 1 && wire == 2) {
                val len = p.readLength()
                return String(data, p.pos, len, Charsets.UTF_8)
            }
            p.skip(wire)
        }
        return ""
    }

    private fun parseIps(data: ByteArray, start: Int, end: Int): List<String> {
        val out = ArrayList<String>()
        val p = Pb(data, start, end)
        while (p.hasMore()) {
            val tag = p.varint().toInt()
            val wire = tag and 7
            if (tag ushr 3 == 2 && wire == 2) {
                val len = p.readLength()
                val c = Pb(data, p.pos, p.pos + len)
                p.pos += len
                var ip: ByteArray? = null
                var prefix = 0
                while (c.hasMore()) {
                    val t = c.varint().toInt()
                    when {
                        t ushr 3 == 1 && t and 7 == 2 -> {
                            val n = c.readLength()
                            ip = data.copyOfRange(c.pos, c.pos + n)
                            c.pos += n
                        }
                        t ushr 3 == 2 && t and 7 == 0 -> prefix = c.varint().toInt()
                        else -> c.skip(t and 7)
                    }
                }
                ip?.takeIf { it.size == 4 || it.size == 16 }?.let {
                    out += InetAddress.getByAddress(it).hostAddress + "/" + prefix
                }
            } else {
                p.skip(wire)
            }
        }
        return out
    }

    private fun parseSites(data: ByteArray, start: Int, end: Int): List<String> {
        val out = ArrayList<String>()
        val p = Pb(data, start, end)
        while (p.hasMore()) {
            val tag = p.varint().toInt()
            val wire = tag and 7
            if (tag ushr 3 == 2 && wire == 2) {
                val len = p.readLength()
                val d = Pb(data, p.pos, p.pos + len)
                p.pos += len
                var type = 0
                var value = ""
                while (d.hasMore()) {
                    val t = d.varint().toInt()
                    when {
                        t ushr 3 == 1 && t and 7 == 0 -> type = d.varint().toInt()
                        t ushr 3 == 2 && t and 7 == 2 -> {
                            val n = d.readLength()
                            value = String(data, d.pos, n, Charsets.UTF_8)
                            d.pos += n
                        }
                        else -> d.skip(t and 7)
                    }
                }
                val prefix = when (type) {
                    0 -> "keyword:"
                    1 -> "regexp:"
                    3 -> "full:"
                    else -> "domain:"
                }
                out += prefix + value
            } else {
                p.skip(wire)
            }
        }
        return out
    }

    private class Pb(val b: ByteArray, var pos: Int, val end: Int) {
        fun hasMore() = pos < end

        fun varint(): Long {
            var result = 0L
            var shift = 0
            while (shift < 64) {
                require(pos < end) { "Truncated protobuf varint" }
                val x = b[pos++].toInt()
                result = result or ((x and 0x7f).toLong() shl shift)
                if (x and 0x80 == 0) return result
                shift += 7
            }
            error("Malformed protobuf varint")
        }

        fun readLength(): Int {
            val len = varint()
            require(len in 0..(end - pos).toLong()) { "Protobuf length out of bounds: $len" }
            return len.toInt()
        }

        fun skip(wire: Int) {
            when (wire) {
                0 -> varint()
                1 -> {
                    require(end - pos >= 8) { "Truncated protobuf fixed64" }
                    pos += 8
                }
                2 -> pos += readLength()
                5 -> {
                    require(end - pos >= 4) { "Truncated protobuf fixed32" }
                    pos += 4
                }
                else -> error("Unsupported protobuf wire type $wire")
            }
        }
    }
}
