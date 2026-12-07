package com.billasradio.app.podcast

import android.util.Xml
import com.google.gson.JsonParser
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser

/** Podcast search (iTunes) and episode lists (RSS feeds). */
object PodcastApi {

    suspend fun search(query: String, country: String = "US"): List<PodcastShow> = withContext(Dispatchers.IO) {
        val term = query.trim()
        if (term.isEmpty()) return@withContext emptyList()
        val cc = country.takeIf { it.length == 2 }?.lowercase() ?: "us"
        val url = "https://itunes.apple.com/search?media=podcast&entity=podcast&country=${enc(cc)}&limit=25&term=${enc(term)}"
        val root = JsonParser.parseString(fetchText(url)).asJsonObject
        root.getAsJsonArray("results").mapNotNull { element ->
            val item = element.asJsonObject
            val feedUrl = item.str("feedUrl")
            val name = item.str("collectionName")
            if (feedUrl.isBlank() || name.isBlank()) return@mapNotNull null
            PodcastShow(
                id = "it-${item.get("collectionId")?.asLong ?: feedUrl.hashCode()}",
                title = name,
                author = item.str("artistName"),
                artworkUrl = item.str("artworkUrl600").ifBlank { item.str("artworkUrl100") },
                feedUrl = feedUrl
            )
        }.distinctBy { it.feedUrl }
    }

    suspend fun fetchEpisodes(show: PodcastShow, limit: Int = 40): List<PodcastEpisode> = withContext(Dispatchers.IO) {
        if (show.feedUrl.isBlank()) return@withContext emptyList()
        parseRss(show, fetchText(show.feedUrl), limit)
    }

    internal fun parseRss(show: PodcastShow, xml: String, limit: Int): List<PodcastEpisode> {
        val episodes = mutableListOf<PodcastEpisode>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(xml.reader())

        var inItem = false
        var title = ""
        var desc = ""
        var audioUrl = ""
        var pubDate = ""
        var duration = 0L
        var guid = ""
        var itemArt = ""
        var channelArt = show.artworkUrl

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && episodes.size < limit) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.lowercase()
                    when {
                        tag == "item" -> {
                            inItem = true
                            title = ""; desc = ""; audioUrl = ""; pubDate = ""; duration = 0L; guid = ""; itemArt = ""
                        }
                        inItem && tag == "title" -> title = readText(parser)
                        inItem && (tag == "description" || tag == "itunes:summary") -> {
                            val text = stripHtml(readText(parser))
                            if (desc.isBlank() || tag == "itunes:summary") desc = text
                        }
                        inItem && tag == "guid" -> guid = readText(parser)
                        inItem && tag == "pubdate" -> pubDate = readText(parser)
                        inItem && tag == "itunes:duration" -> duration = parseDurationMs(readText(parser))
                        inItem && tag == "enclosure" -> {
                            val u = parser.getAttributeValue(null, "url").orEmpty().trim()
                            val type = parser.getAttributeValue(null, "type").orEmpty().lowercase()
                            if (u.startsWith("http") && (type.isBlank() || type.contains("audio") || u.contains(".mp3") || u.contains(".m4a"))) {
                                audioUrl = u
                            }
                        }
                        inItem && (tag == "itunes:image" || tag == "media:thumbnail") -> {
                            val href = parser.getAttributeValue(null, "href") ?: parser.getAttributeValue(null, "url")
                            if (!href.isNullOrBlank()) itemArt = href.trim()
                        }
                        !inItem && tag == "itunes:image" && channelArt.isBlank() -> {
                            parser.getAttributeValue(null, "href")?.takeIf { it.isNotBlank() }?.let { channelArt = it.trim() }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.equals("item", ignoreCase = true) && inItem) {
                        inItem = false
                        if (audioUrl.isNotBlank() && title.isNotBlank()) {
                            val rawId = guid.ifBlank { audioUrl }
                            episodes += PodcastEpisode(
                                id = sha1Short("${show.id}|$rawId"),
                                podcastId = show.id,
                                podcastTitle = show.title,
                                podcastArtwork = itemArt.ifBlank { channelArt },
                                title = stripHtml(title).trim(),
                                description = desc.take(360),
                                audioUrl = audioUrl,
                                pubDate = pubDate,
                                durationMs = duration
                            )
                        }
                    }
                }
            }
            event = runCatching { parser.next() }.getOrDefault(XmlPullParser.END_DOCUMENT)
        }
        return episodes
    }

    private fun readText(parser: XmlPullParser): String {
        val sb = StringBuilder()
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> if (depth == 1) sb.append(parser.text)
            }
        }
        return sb.toString().trim()
    }

    private fun stripHtml(text: String): String =
        text.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim()

    /** "1:02:03", "45:10" or plain seconds to milliseconds. */
    private fun parseDurationMs(raw: String): Long {
        val parts = raw.trim().split(":").map { it.trim().toLongOrNull() ?: return 0L }
        val seconds = when (parts.size) {
            1 -> parts[0]
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> return 0L
        }
        return seconds * 1000L
    }

    private fun sha1Short(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray())
            .joinToString("") { "%02x".format(it) }.take(16)

    private fun enc(text: String) = URLEncoder.encode(text, "UTF-8")

    private fun fetchText(urlString: String): String {
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", "BillasRadio-Android")
        }
        try {
            check(connection.responseCode == HttpURLConnection.HTTP_OK) { "HTTP ${connection.responseCode}" }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun com.google.gson.JsonObject.str(key: String): String =
        get(key)?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
}
