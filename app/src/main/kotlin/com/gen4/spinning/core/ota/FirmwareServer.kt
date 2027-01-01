package com.gen4.spinning.core.ota

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

data class FirmwareEntry(
    val machine: String, val hwRev: Int, val version: String,
    val url: String, val sha256: String, val notes: String,
)

/** Reads manifest.json and the .g4fw files that tools/gen4_ota.py makes, from any plain HTTPS folder. */
class FirmwareServer(private val cacheDir: File) {

    companion object {
        /** TODO GEN4: put the address of your manifest.json here. It must start with https:// */
        const val MANIFEST_URL = ""
        private const val MAX_BYTES = 256 * 1024
    }

    val isConfigured: Boolean get() = MANIFEST_URL.startsWith("https://")

    /** Newest list from the server; without internet, the list from last time. */
    fun list(): List<FirmwareEntry> {
        val saved = File(cacheDir, "manifest.json")
        val text = try {
            String(get(MANIFEST_URL), Charsets.UTF_8).also { parse(it); cacheDir.mkdirs(); saved.writeText(it) }
        } catch (e: IOException) {
            if (saved.exists()) saved.readText() else throw e
        }
        return parse(text)
    }

    /** Downloaded files stay on the phone, so an update also works where the mill has no signal. */
    fun fetch(entry: FirmwareEntry): ByteArray {
        val file = File(cacheDir, "${entry.sha256.filter { it.isLetterOrDigit() }}.g4fw")
        if (file.exists()) file.readBytes().let { if (sha256(it) == entry.sha256) return it }
        val data = get(entry.url)
        if (sha256(data) != entry.sha256) throw IOException("The download is damaged. Try again.")
        cacheDir.mkdirs()
        file.writeBytes(data)
        return data
    }

    private fun parse(text: String): List<FirmwareEntry> = try {
        val list = JSONObject(text).getJSONArray("firmware")
        (0 until list.length()).map { i ->
            val o = list.getJSONObject(i)
            FirmwareEntry(
                machine = o.getString("machine"), hwRev = o.getInt("hw"), version = o.getString("version"),
                url = URL(URL(MANIFEST_URL), o.getString("file")).toString(),
                sha256 = o.getString("sha256").lowercase(), notes = o.optString("notes"),
            )
        }
    } catch (e: org.json.JSONException) { throw IOException("The firmware list on the server cannot be read") }

    private fun get(address: String): ByteArray {
        val c = URL(address).openConnection() as? HttpsURLConnection ?: throw IOException("Only https addresses are allowed")
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        try {
            if (c.responseCode != 200) throw IOException("The server answered ${c.responseCode}")
            val out = ByteArrayOutputStream()
            c.inputStream.use { input ->
                val buf = ByteArray(8192)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX_BYTES) throw IOException("The file on the server is too big")
                }
            }
            return out.toByteArray()
        } finally { c.disconnect() }
    }

    private fun sha256(d: ByteArray) = MessageDigest.getInstance("SHA-256").digest(d).joinToString("") { "%02x".format(it) }
}
