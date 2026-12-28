package dev.dariondong.hamsky.data

import android.content.Context
import android.os.Build
import android.text.Html
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.File
import java.io.StringReader
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.parsers.DocumentBuilder

private data class RssSource(
    val id: String,
    val name: String,
    val url: String,
)

private sealed interface FeedFetchResult {
    data class Success(val source: RssSource, val items: List<RssItem>) : FeedFetchResult
    data class Failure(val source: RssSource, val message: String) : FeedFetchResult
}

/**
 * Three public ham-radio feeds, parsed with a small local RSS reader. Feed
 * items and AI translations are cached in app-private files.
 */
class RssRepository(context: Context) {
    private val appContext = context.applicationContext
    private val cacheDir = File(appContext.filesDir, "rss-cache").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .build()
    private val mutex = Mutex()

    private var initialized = false
    private val _snapshot = MutableStateFlow(RssSnapshot())
    val snapshot: StateFlow<RssSnapshot> = _snapshot.asStateFlow()

    private val _translations = MutableStateFlow<Map<String, RssTranslation>>(emptyMap())
    val translations: StateFlow<Map<String, RssTranslation>> = _translations.asStateFlow()

    suspend fun initialize() {
        if (initialized) return
        mutex.withLock {
            if (initialized) return@withLock
            withContext(Dispatchers.IO) {
                readCache()
            }
            initialized = true
        }
    }

    suspend fun refresh(force: Boolean = false) {
        initialize()
        if (!force && System.currentTimeMillis() - _snapshot.value.lastUpdatedMs < RSS_TTL_MS) return
        if (_snapshot.value.loading) return
        mutex.withLock {
            if (_snapshot.value.loading) return
            if (!force && System.currentTimeMillis() - _snapshot.value.lastUpdatedMs < RSS_TTL_MS) return
            _snapshot.update { it.copy(loading = true, error = null) }
            val results = coroutineScope {
                SOURCES.map { source ->
                    async(Dispatchers.IO) { fetchFeed(source) }
                }.awaitAll()
            }
            val successes = results.filterIsInstance<FeedFetchResult.Success>()
            val failures = results.filterIsInstance<FeedFetchResult.Failure>()
            if (successes.isEmpty()) {
                _snapshot.update {
                    it.copy(
                        loading = false,
                        error = "资讯更新失败，请检查网络后重试",
                    )
                }
                return@withLock
            }
            val merged = successes.flatMap { it.items }
                .distinctBy { it.id }
                .sortedByDescending { it.publishedMs }
                .take(MAX_ITEMS)
            val now = System.currentTimeMillis()
            writeCache(merged)
            _snapshot.update {
                it.copy(
                    items = merged,
                    loading = false,
                    error = if (failures.isEmpty()) null else "部分订阅源更新失败",
                    lastUpdatedMs = now,
                )
            }
        }
    }

    suspend fun setTranslation(itemId: String, translation: RssTranslation) {
        _translations.update { it + (itemId to translation) }
        withContext(Dispatchers.IO) {
            writeWithAtomicReplace(
                File(cacheDir, "translations.json"),
                json.encodeToString(_translations.value),
            )
        }
    }

    // -----------------------------------------------------------------------
    // Fetching and parsing
    // -----------------------------------------------------------------------

    private fun fetchFeed(source: RssSource): FeedFetchResult {
        return try {
            val request = Request.Builder()
                .url(source.url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/rss+xml, application/xml, text/xml, */*")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    FeedFetchResult.Failure(source, "HTTP ${response.code}")
                } else {
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) {
                        FeedFetchResult.Failure(source, "响应为空")
                    } else {
                        FeedFetchResult.Success(source, parseFeed(source, body))
                    }
                }
            }
        } catch (t: Throwable) {
            val message = when (t) {
                is SocketTimeoutException -> "请求超时"
                is UnknownHostException -> "无法连接网络"
                else -> t.message?.take(50) ?: "网络错误"
            }
            FeedFetchResult.Failure(source, message)
        }
    }

    private fun parseFeed(source: RssSource, xml: String): List<RssItem> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val builder: DocumentBuilder = factory.newDocumentBuilder()
        val document = builder.parse(InputSource(StringReader(xml)))
        val nodes = document.getElementsByTagName("item")
        val items = mutableListOf<RssItem>()
        val limit = minOf(nodes.length, MAX_ITEMS_PER_SOURCE)
        for (index in 0 until limit) {
            val element = nodes.item(index) as? Element ?: continue
            val title = cleanText(child(element, "title"))
            if (title.isBlank()) continue
            val rawLink = child(element, "link").trim()
            val guid = child(element, "guid").trim()
            val link = when {
                rawLink.startsWith("http://") || rawLink.startsWith("https://") -> rawLink
                guid.startsWith("http://") || guid.startsWith("https://") -> guid
                else -> ""
            }
            val description = cleanText(
                child(element, "description").ifBlank { child(element, "encoded") },
            ).take(600)
            val published = parseDate(child(element, "pubDate"))
                ?: parseDate(child(element, "date"))
                ?: 0L
            val id = link.ifBlank { guid }.ifBlank { "${source.id}:${published}:$title" }
            items += RssItem(
                id = id,
                sourceId = source.id,
                sourceName = source.name,
                title = title,
                link = link,
                publishedMs = published,
                summary = description,
            )
        }
        return items
    }

    private fun child(element: Element, tag: String): String {
        val nodes = element.getElementsByTagName(tag)
        if (nodes.length == 0) return ""
        return nodes.item(0).textContent.orEmpty()
    }

    private fun cleanText(input: String): String {
        if (input.isBlank()) return ""
        // Keep a space where block tags separated paragraphs; otherwise
        // "ANS-361" + "December 27" would render as "ANS-361December 27".
        val spacedHtml = input
            .replace(Regex("(?i)<br\\s*/?>"), " ")
            .replace(Regex("(?i)</(p|div|li|tr|h[1-6])>"), " ")
            .replace(Regex("(?i)<li[^>]*>"), "• ")
            .replace(Regex("(?is)<a[^>]*class=[\"']read-more[\"'][^>]*>.*?</a>"), " ")
        val decoded = if (Build.VERSION.SDK_INT >= 24) {
            Html.fromHtml(spacedHtml, Html.FROM_HTML_MODE_LEGACY).toString()
        } else {
            @Suppress("DEPRECATION")
            Html.fromHtml(spacedHtml).toString()
        }
        // Some WordPress excerpts (notably AMSAT) concatenate the issue number
        // and the date, e.g. "ANS-361December 27". Restore that word boundary.
        return decoded
            .replace(Regex("(?<=\\d)(?=[A-Z][a-z])"), " ")
            .replace(Regex("\\s*\\*\\s*"), " • ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun parseDate(raw: String): Long? {
        if (raw.isBlank()) return null
        return runCatching {
            ZonedDateTime.parse(raw.trim(), DateTimeFormatter.RFC_1123_DATE_TIME)
                .toInstant().toEpochMilli()
        }.getOrNull() ?: runCatching {
            OffsetDateTime.parse(raw.trim(), DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                .toInstant().toEpochMilli()
        }.getOrNull()
    }

    // -----------------------------------------------------------------------
    // Cache
    // -----------------------------------------------------------------------

    private fun readCache() {
        val items = readJsonFile<List<RssItem>>("items.json") ?: emptyList()
        val translations = readJsonFile<Map<String, RssTranslation>>("translations.json") ?: emptyMap()
        _snapshot.value = RssSnapshot(items = items, lastUpdatedMs = 0L)
        _translations.value = translations
    }

    private inline fun <reified T> readJsonFile(name: String): T? {
        val file = File(cacheDir, name)
        if (!file.isFile) return null
        return runCatching { json.decodeFromString<T>(file.readText(Charsets.UTF_8)) }.getOrNull()
    }

    private fun writeCache(items: List<RssItem>) {
        writeWithAtomicReplace(File(cacheDir, "items.json"), json.encodeToString(items))
    }

    private fun writeWithAtomicReplace(file: File, content: String) {
        cacheDir.mkdirs()
        val temp = File(cacheDir, "${file.name}.tmp")
        temp.writeText(content, Charsets.UTF_8)
        if (!temp.renameTo(file)) {
            file.writeText(content, Charsets.UTF_8)
            temp.delete()
        }
    }

    companion object {
        private const val USER_AGENT = "HamSky/0.2 (+https://github.com/dariondong/HamSky)"
        private const val RSS_TTL_MS = 15 * 60 * 1000L
        private const val MAX_ITEMS = 60
        private const val MAX_ITEMS_PER_SOURCE = 20

        private val SOURCES = listOf(
            RssSource("amsat", "AMSAT", "https://www.amsat.org/feed/"),
            RssSource("amsat_uk", "AMSAT-UK", "https://amsat-uk.org/feed/"),
            RssSource("arrl", "ARRL", "https://www.arrl.org/arrl.rss"),
        )
    }
}
