package com.billasradio.app.network

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** Latest release published on GitHub. */
data class AppUpdateInfo(
    val version: String,
    val releaseNotes: String,
    val releasePageUrl: String,
    /** Direct link to the attached .apk, if the release has one. */
    val apkUrl: String?
) {
    val downloadUrl: String get() = apkUrl ?: releasePageUrl
}

/**
 * Checks for a newer version of the app.
 *
 * The update server URL is not configured yet. Set [LATEST_RELEASE_URL] and
 * [RELEASES_PAGE_URL] to your own endpoints; until then the check reports an error.
 * Parsed with JsonParser rather than Gson reflection so R8/minify in
 * release builds can't strip the fields.
 */
object UpdateChecker {
    /** Endpoint returning the latest release as JSON (tag_name, html_url, body, assets). */
    private const val LATEST_RELEASE_URL = ""
    const val RELEASES_PAGE_URL = ""

    /** Fetches the latest release. Throws on network/parse errors. */
    suspend fun fetchLatestRelease(): AppUpdateInfo = withContext(Dispatchers.IO) {
        check(LATEST_RELEASE_URL.isNotBlank()) { "Update server is not configured" }
        val connection = (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "BillasRadio-Android")
        }
        try {
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) error("GitHub API returned HTTP $code")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JsonParser.parseString(body).asJsonObject

            val tag = json.get("tag_name")?.takeIf { !it.isJsonNull }?.asString
                ?: error("Release has no tag")
            val pageUrl = json.get("html_url")?.takeIf { !it.isJsonNull }?.asString ?: RELEASES_PAGE_URL
            val notes = json.get("body")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
            val apkUrl = json.getAsJsonArray("assets")
                ?.map { it.asJsonObject }
                ?.firstOrNull { it.get("name")?.asString?.endsWith(".apk", ignoreCase = true) == true }
                ?.get("browser_download_url")?.asString

            AppUpdateInfo(
                version = normalizeVersion(tag),
                releaseNotes = notes.trim(),
                releasePageUrl = pageUrl,
                apkUrl = apkUrl
            )
        } finally {
            connection.disconnect()
        }
    }

    /** "v1.7.4" / "1.7.4-debug" -> "1.7.4" */
    fun normalizeVersion(version: String): String =
        version.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore(' ')

    /** True if [candidate] is a higher version than [current] (numeric, dot-separated). */
    fun isNewer(candidate: String, current: String): Boolean {
        val a = normalizeVersion(candidate).split('.').map { it.toIntOrNull() ?: 0 }
        val b = normalizeVersion(current).split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
