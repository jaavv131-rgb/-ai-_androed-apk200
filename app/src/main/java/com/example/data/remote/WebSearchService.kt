package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class WebSearchResult(
    val title: String,
    val url: String,
    val snippet: String,
    val imageUrl: String? = null
)

data class WebPageContent(
    val url: String,
    val title: String,
    val cleanText: String
)

class WebSearchService(private val context: Context) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun isOnline(): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(false)

    fun shouldSearchInternet(prompt: String): Boolean {
        val lower = prompt.trim().lowercase()
        if (lower.length < 4) return false
        val casualPhrases = listOf(
            "مرحبا", "اهلا", "أهلاً", "هلا", "السلام عليكم", "صباح الخير", "مساء الخير",
            "شلونك", "كيفك", "شو أخبارك", "شخبارك", "يسلمو", "شكرا", "شكراً",
            "نكتة", "اضحك", "فزورة", "مزح", "بمزح", "تصبح على خير", "باي"
        )
        if (casualPhrases.any { lower == it || (lower.startsWith(it) && lower.length < 24) }) {
            return false
        }
        val searchTriggers = listOf(
            "ابحث", "بحث عن", "دور على", "شو صار", "أخبار", "اخبار", "اليوم", "حاليا", "حالياً",
            "سعر", "صرف", "الدولار", "الليرة", "الذهب", "طقس", "حالة الجو", "مباراة", "نتيجة",
            "رابط", "موقع", "تحديث", "أحدث", "احدث", "2025", "2026", "كم سعر", "وين صارت"
        )
        return searchTriggers.any { it in lower }
    }

    suspend fun searchWeb(query: String, limit: Int = 6): Result<List<WebSearchResult>> =
        withContext(Dispatchers.IO) {
            if (!isOnline()) {
                return@withContext Result.failure(IllegalStateException("لا يوجد اتصال بالإنترنت حالياً."))
            }
            val results = mutableListOf<WebSearchResult>()
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")

            // 1. DuckDuckGo HTML search
            runCatching {
                val req = Request.Builder()
                    .url("https://html.duckduckgo.com/html/?q=$encoded")
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36")
                    .header("Accept-Language", "ar,en;q=0.9")
                    .build()
                client.newCall(req).execute().use { resp ->
                    val html = resp.body?.string().orEmpty()
                    if (resp.isSuccessful && html.isNotBlank()) {
                        val blockRegex = Regex(
                            """<a[^>]*class="result__a"[^>]*href="([^"]+)"[^>]*>(.*?)</a>.*?<a[^>]*class="result__snippet"[^>]*>(.*?)</a>""",
                            setOf(RegexOption.DOT_MATCHES_ALL)
                        )
                        for (match in blockRegex.findAll(html)) {
                            if (results.size >= limit) break
                            val rawHref = match.groupValues[1]
                            val cleanUrl = extractRealDuckDuckGoUrl(rawHref)
                            val title = stripHtml(match.groupValues[2])
                            val snippet = stripHtml(match.groupValues[3])
                            if (cleanUrl.startsWith("http") && title.isNotBlank()) {
                                results.add(WebSearchResult(title, cleanUrl, snippet))
                            }
                        }
                    }
                }
            }

            // 2. Wikipedia Arabic API with real thumbnails & extracts
            if (results.size < limit) {
                runCatching {
                    val wikiReq = Request.Builder()
                        .url(
                            "https://ar.wikipedia.org/w/api.php?action=query&generator=search" +
                                "&gsrsearch=$encoded&gsrlimit=4&prop=pageimages|extracts" +
                                "&piprop=thumbnail&pithumbsize=320&exintro=1&explaintext=1&exsentences=2&format=json"
                        )
                        .header("User-Agent", "ShamAI-Android/1.0")
                        .build()
                    client.newCall(wikiReq).execute().use { resp ->
                        val jsonStr = resp.body?.string().orEmpty()
                        if (resp.isSuccessful && jsonStr.isNotBlank()) {
                            parseWikipediaGeneratorResponse(jsonStr).forEach { wikiItem ->
                                if (results.size < limit && results.none { it.url == wikiItem.url }) {
                                    results.add(wikiItem)
                                }
                            }
                        }
                    }
                }
            }

            if (results.isEmpty()) {
                Result.failure(IllegalStateException("لم يتم العثور على نتائج بحث مباشرة لهذا الاستعلام."))
            } else {
                Result.success(results.take(limit))
            }
        }

    internal fun parseWikipediaGeneratorResponse(jsonStr: String): List<WebSearchResult> {
        val pages = JSONObject(jsonStr).optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
        val parsed = mutableListOf<WebSearchResult>()
        val keys = pages.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val obj = pages.optJSONObject(key) ?: continue
            val title = obj.optString("title").trim()
            if (title.isBlank()) continue
            val extract = obj.optString("extract").trim()
            val thumb = obj.optJSONObject("thumbnail")?.optString("source")?.takeIf { it.startsWith("http") }
            val url = "https://ar.wikipedia.org/wiki/${URLEncoder.encode(title.replace(' ', '_'), "UTF-8")}"
            parsed.add(
                WebSearchResult(
                    title = title,
                    url = url,
                    snippet = extract.ifBlank { "مقالة موثوقة من ويكيبيديا العربية" },
                    imageUrl = thumb
                )
            )
        }
        return parsed
    }

    suspend fun fetchPageContent(url: String): Result<WebPageContent> =
        withContext(Dispatchers.IO) {
            if (!isOnline()) {
                return@withContext Result.failure(IllegalStateException("لا يوجد اتصال بالإنترنت."))
            }
            val normalizedUrl = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
            runCatching {
                val req = Request.Builder()
                    .url(normalizedUrl)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36")
                    .build()
                client.newCall(req).execute().use { resp ->
                    val html = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val title = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                        .find(html)?.groupValues?.get(1)?.let(::stripHtml).orEmpty().ifBlank { normalizedUrl }
                    val noScripts = html
                        .replace(Regex("""<script[^>]*>.*?</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
                        .replace(Regex("""<style[^>]*>.*?</style>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
                    val text = stripHtml(noScripts).take(12000)
                    WebPageContent(normalizedUrl, title, text)
                }
            }
        }

    private fun extractRealDuckDuckGoUrl(rawHref: String): String {
        val uddgIndex = rawHref.indexOf("uddg=")
        if (uddgIndex >= 0) {
            val sub = rawHref.substring(uddgIndex + 5).substringBefore("&")
            return runCatching { URLDecoder.decode(sub, "UTF-8") }.getOrDefault(rawHref)
        }
        return if (rawHref.startsWith("//")) "https:$rawHref" else rawHref
    }

    private fun stripHtml(input: String): String {
        return input
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
