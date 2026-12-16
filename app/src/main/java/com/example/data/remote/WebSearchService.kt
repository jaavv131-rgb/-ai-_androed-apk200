package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

enum class SourceCredibilityTier(
    val key: String,
    val arabicBadge: String,
    val priorityScore: Int
) {
    OFFICIAL_GOV_EDU("official", "رسمي / أكاديمي", 100),
    TECH_DOCS("tech_docs", "توثيق تقني معتمد", 90),
    ENCYCLOPEDIA("encyclopedia", "موسوعي / علمي", 80),
    NEWS_MEDIA("news", "إخباري موثوق", 70),
    GENERAL("general", "مصدر ويب عام", 40),
    PUBLIC_SOCIAL("social", "تواصل عام (تحقّق)", 20)
}

data class WebSearchResult(
    val title: String,
    val url: String,
    val snippet: String,
    val imageUrl: String? = null,
    val credibilityTier: SourceCredibilityTier = SourceCredibilityTier.GENERAL,
    val publishedDate: String? = null,
    val domain: String = ""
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
            "رابط", "موقع", "تحديث", "أحدث", "احدث", "2025", "2026", "2027", "كم سعر", "وين صارت",
            "رسمي", "قانون", "وثائق", "توثيق", "إصدار", "جامعة", "دراسة", "بحث علمي",
            "latest", "news", "price", "weather", "official", "docs", "who is"
        )
        return searchTriggers.any { it in lower }
    }

    suspend fun searchWeb(query: String, limit: Int = 6): Result<List<WebSearchResult>> =
        withContext(Dispatchers.IO) {
            if (!isOnline()) {
                return@withContext Result.failure(IllegalStateException("لا يوجد اتصال بالإنترنت حالياً."))
            }
            val rawResults = mutableListOf<WebSearchResult>()
            val fetchCap = (limit * 2).coerceAtMost(14)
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
                            if (rawResults.size >= fetchCap) break
                            val rawHref = match.groupValues[1]
                            val cleanUrl = extractRealDuckDuckGoUrl(rawHref)
                            val title = stripHtml(match.groupValues[2])
                            val snippet = stripHtml(match.groupValues[3])
                            if (cleanUrl.startsWith("http") && title.isNotBlank()) {
                                rawResults.add(enrichResult(title, cleanUrl, snippet))
                            }
                        }
                    }
                }
            }

            // 2. Wikipedia Arabic API with real thumbnails & extracts
            if (rawResults.size < fetchCap) {
                fetchWikipedia(lang = "ar", encodedQuery = encoded, maxItems = 4).forEach { item ->
                    if (rawResults.none { normalizeUrlForDedup(it.url) == normalizeUrlForDedup(item.url) }) {
                        rawResults.add(item)
                    }
                }
            }

            // 3. Wikipedia English API for technical/Latin queries when more verified results help
            val hasLatin = query.any { it in 'a'..'z' || it in 'A'..'Z' }
            if (hasLatin && rawResults.size < fetchCap) {
                fetchWikipedia(lang = "en", encodedQuery = encoded, maxItems = 3).forEach { item ->
                    if (rawResults.none { normalizeUrlForDedup(it.url) == normalizeUrlForDedup(item.url) }) {
                        rawResults.add(item)
                    }
                }
            }

            // Deduplicate and rank by source credibility (preserving order within the same tier)
            val ranked = rankAndDeduplicate(rawResults, limit)
            if (ranked.isEmpty()) {
                Result.failure(IllegalStateException("لم يتم العثور على نتائج بحث مباشرة لهذا الاستعلام."))
            } else {
                Result.success(ranked)
            }
        }

    private fun fetchWikipedia(lang: String, encodedQuery: String, maxItems: Int): List<WebSearchResult> =
        runCatching {
            val wikiReq = Request.Builder()
                .url(
                    "https://$lang.wikipedia.org/w/api.php?action=query&generator=search" +
                        "&gsrsearch=$encodedQuery&gsrlimit=$maxItems&prop=pageimages|extracts|info" +
                        "&piprop=thumbnail&pithumbsize=320&exintro=1&explaintext=1&exsentences=2&format=json"
                )
                .header("User-Agent", "ShamAI-Android/2.0")
                .build()
            client.newCall(wikiReq).execute().use { resp ->
                val jsonStr = resp.body?.string().orEmpty()
                if (resp.isSuccessful && jsonStr.isNotBlank()) {
                    parseWikipediaGeneratorResponse(jsonStr, lang)
                } else emptyList()
            }
        }.getOrDefault(emptyList())

    internal fun parseWikipediaGeneratorResponse(jsonStr: String, lang: String = "ar"): List<WebSearchResult> {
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
            val touched = obj.optString("touched").takeIf { it.length >= 10 }?.substring(0, 10)
            val url = "https://$lang.wikipedia.org/wiki/${URLEncoder.encode(title.replace(' ', '_'), "UTF-8")}"
            parsed.add(
                enrichResult(
                    title = title,
                    url = url,
                    snippet = extract.ifBlank {
                        if (lang == "ar") "مقالة موثوقة من ويكيبيديا العربية" else "Reference article from Wikipedia"
                    },
                    imageUrl = thumb,
                    explicitDate = touched
                )
            )
        }
        return parsed
    }

    internal fun enrichResult(
        title: String,
        url: String,
        snippet: String,
        imageUrl: String? = null,
        explicitDate: String? = null
    ): WebSearchResult {
        val domain = extractDomain(url)
        val tier = classifyDomainCredibility(domain)
        val date = explicitDate ?: extractDateHint("$title $snippet")
        return WebSearchResult(
            title = title,
            url = url,
            snippet = snippet,
            imageUrl = imageUrl,
            credibilityTier = tier,
            publishedDate = date,
            domain = domain
        )
    }

    internal fun rankAndDeduplicate(results: List<WebSearchResult>, limit: Int): List<WebSearchResult> {
        val seen = HashSet<String>()
        val unique = results.filter { seen.add(normalizeUrlForDedup(it.url)) }
        return unique
            .withIndex()
            .sortedWith(compareByDescending<IndexedValue<WebSearchResult>> { it.value.credibilityTier.priorityScore }.thenBy { it.index })
            .map { it.value }
            .take(limit)
    }

    internal fun extractDomain(url: String): String = runCatching {
        URI(url).host?.lowercase()?.removePrefix("www.").orEmpty()
    }.getOrDefault("")

    internal fun classifyDomainCredibility(domain: String): SourceCredibilityTier {
        if (domain.isBlank()) return SourceCredibilityTier.GENERAL
        if (domain.endsWith(".gov") || domain.contains(".gov.") ||
            domain.endsWith(".edu") || domain.contains(".edu.") ||
            domain.contains(".ac.") || domain.endsWith(".int") ||
            domain in setOf("un.org", "who.int", "unesco.org", "unicef.org", "worldbank.org", "imf.org")
        ) {
            return SourceCredibilityTier.OFFICIAL_GOV_EDU
        }
        val techDomains = listOf(
            "developer.android.com", "android.com", "kotlinlang.org", "developer.mozilla.org",
            "w3.org", "ietf.org", "python.org", "docs.python.org", "react.dev", "nodejs.org",
            "firebase.google.com", "cloud.google.com", "developers.google.com", "learn.microsoft.com",
            "developer.apple.com", "github.com", "rust-lang.org", "go.dev", "typescriptlang.org",
            "openjdk.org", "gradle.org"
        )
        if (techDomains.any { domain == it || domain.endsWith(".$it") } || domain.startsWith("docs.")) {
            return SourceCredibilityTier.TECH_DOCS
        }
        val scienceDomains = listOf(
            "wikipedia.org", "britannica.com", "arxiv.org", "nature.com",
            "science.org", "sciencedirect.com", "ieee.org", "acm.org", "pubmed.ncbi.nlm.nih.gov",
            "scholar.google.com", "ncbi.nlm.nih.gov"
        )
        if (scienceDomains.any { domain == it || domain.endsWith(".$it") }) {
            return SourceCredibilityTier.ENCYCLOPEDIA
        }
        val newsDomains = listOf(
            "reuters.com", "apnews.com", "bbc.com", "bbc.co.uk", "aljazeera.net", "aljazeera.com",
            "dw.com", "france24.com", "alaraby.co.uk", "theguardian.com", "nytimes.com",
            "bloomberg.com", "sana.sy", "euronews.com"
        )
        if (newsDomains.any { domain == it || domain.endsWith(".$it") }) {
            return SourceCredibilityTier.NEWS_MEDIA
        }
        val socialDomains = listOf(
            "x.com", "twitter.com", "facebook.com", "m.facebook.com", "instagram.com",
            "tiktok.com", "youtube.com", "youtu.be", "linkedin.com", "t.me", "reddit.com", "threads.net"
        )
        if (socialDomains.any { domain == it || domain.endsWith(".$it") }) {
            return SourceCredibilityTier.PUBLIC_SOCIAL
        }
        return SourceCredibilityTier.GENERAL
    }

    private fun extractDateHint(text: String): String? {
        Regex("""\b(20\d{2}[-/]\d{2}[-/]\d{2})\b""").find(text)?.let {
            return it.groupValues[1].replace('/', '-')
        }
        Regex("""\b(\d{1,2}\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+20\d{2})\b""", RegexOption.IGNORE_CASE)
            .find(text)?.let { return it.groupValues[1] }
        Regex("""\b((?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+\d{1,2},?\s+20\d{2})\b""", RegexOption.IGNORE_CASE)
            .find(text)?.let { return it.groupValues[1] }
        return null
    }

    private fun normalizeUrlForDedup(url: String): String =
        url.trim().lowercase().removeSuffix("/").substringBefore("#")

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
