package app.mybox.core

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * The geoip.dat / geosite.dat lists that Xray uses for country based routing.
 * A copy ships inside the APK; [update] can replace it with the latest release.
 */
object GeoFiles {
    const val BUNDLED_TAG = "202610031001"
    private const val REPO = "Chocolate4U/Iran-v2ray-rules"
    private const val DOWNLOAD_PREFIX = "https://github.com/$REPO/releases/download/"
    private val NAMES = listOf("geoip.dat", "geosite.dat")

    /** Makes sure the files exist where Xray looks for them (the app's files dir). */
    fun ensure(ctx: Context) {
        for (name in NAMES) {
            val f = File(ctx.filesDir, name)
            if (f.exists() && f.length() > 0) continue
            ctx.assets.open(name).use { input -> f.outputStream().use { input.copyTo(it) } }
        }
    }

    /**
     * Downloads the newest release from the pinned repository. Each file is checked against the
     * SHA-256 that GitHub publishes for the release asset, and nothing is replaced unless both
     * files verify. Returns the release tag. This protects against corrupted downloads; it does
     * not protect against a compromised repository, which is why updating is manual.
     */
    fun update(ctx: Context): String {
        val release = JSONObject(httpGet("https://api.github.com/repos/$REPO/releases/latest").readText())
        val tag = release.getString("tag_name")
        val assets = release.getJSONArray("assets")
        val staged = mutableListOf<Pair<File, File>>()
        try {
            for (name in NAMES) {
                val asset = (0 until assets.length()).map { assets.getJSONObject(it) }
                    .firstOrNull { it.getString("name") == name } ?: error("$name is missing from release $tag")
                val url = asset.getString("browser_download_url")
                require(url.startsWith(DOWNLOAD_PREFIX)) { "Unexpected download address" }
                val expected = asset.optString("digest").removePrefix("sha256:").lowercase()
                require(expected.length == 64) { "No checksum published for $name" }

                val tmp = File(ctx.filesDir, "$name.tmp")
                val md = MessageDigest.getInstance("SHA-256")
                httpGet(url).use { input ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            md.update(buf, 0, n)
                            out.write(buf, 0, n)
                        }
                    }
                }
                val actual = md.digest().joinToString("") { "%02x".format(it) }
                require(actual == expected) { "Checksum mismatch for $name" }
                staged += tmp to File(ctx.filesDir, name)
            }
            staged.forEach { (tmp, dest) ->
                Files.move(tmp.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            staged.forEach { it.first.delete() }
            NAMES.forEach { File(ctx.filesDir, "$it.tmp").delete() }
        }
        return tag
    }

    private fun httpGet(url: String): java.io.InputStream {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 60_000
        c.setRequestProperty("User-Agent", "MyV2Box/1.0")
        c.setRequestProperty("Accept", "application/vnd.github+json, application/octet-stream")
        return c.inputStream
    }

    private fun java.io.InputStream.readText() = bufferedReader().use { it.readText() }
}
