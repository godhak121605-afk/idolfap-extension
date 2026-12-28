package eu.kanade.tachiyomi.extension.all.idolfap

import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.interceptor.rateLimit
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.util.asJsoup
import okhttp3.FormBody
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONException
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import rx.Observable
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

class IdolFap : HttpSource() {

    override val name = "IdolFap"
    override val baseUrl = "https://idolfap.com"
    override val lang = "all"
    override val versionId = 1
    override val id = 5571223948171201L
    override val supportsLatest = true

    override val client: OkHttpClient = network.client.newBuilder()
        .rateLimit(3, 1, TimeUnit.SECONDS)
        .build()

    override fun headersBuilder(): Headers.Builder = super.headersBuilder()
        .set("User-Agent", USER_AGENT)
        .set("Accept", ACCEPT)
        .set("Accept-Language", "en-US,en;q=0.9")
        .set("Referer", "$baseUrl/")

    // ---------- Feed: Popular and Latest ----------

    override fun popularMangaRequest(page: Int): Request = GET(feedUrl(page), headers)

    override fun popularMangaParse(response: Response): MangasPage = feedPage(response)

    override fun latestUpdatesRequest(page: Int): Request = GET(feedUrl(page), headers)

    override fun latestUpdatesParse(response: Response): MangasPage = feedPage(response)

    private fun feedPage(response: Response): MangasPage {
        val doc = response.asJsoup()
        return MangasPage(parseFeedMangas(doc), hasNextPage(doc))
    }

    private fun feedUrl(page: Int): String =
        if (page <= 1) "$baseUrl/" else "$baseUrl/page/$page/"

    private fun parseFeedMangas(doc: Document): List<SManga> {
        val result = LinkedHashMap<String, SManga>()
        doc.select("article.post[data-id]").forEach { article ->
            val manga = articleToManga(article) ?: return@forEach
            result.putIfAbsent(manga.url, manga)
        }
        return result.values.toList()
    }

    private fun articleToManga(article: Element): SManga? {
        val categoryLinks = article.select("div.post-categories a[href]")
        val idol = categoryLinks.firstOrNull { it.attr("href").trim().startsWith("/idols/") } ?: return null
        val path = idolPathFromHref(idol.attr("href")) ?: return null

        val title = article.selectFirst("div.post-details-left a")?.text()?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: idol.text().trim().ifEmpty { path.trim('/').substringAfterLast('/') }

        val thumb = article.selectFirst("img")
            ?.let { it.attr("data-src").trim().ifEmpty { it.attr("src").trim() } }
            ?.takeIf { it.isNotEmpty() }
            ?.let(::absUrl)

        return SManga.create().apply {
            url = path
            this.title = title
            thumbnail_url = thumb
        }
    }

    // ---------- Search and Browse ----------

    override fun getFilterList(): FilterList = FilterList(
        Filter.Header("Empty search lists the idol A-Z index"),
        Filter.Header("Tag applies to a name search, e.g. aespa + nude"),
        TagFilter(),
    )

    override fun searchMangaRequest(page: Int, query: String, filters: FilterList): Request {
        val tag = filters.selectedTag()
        val requestHeaders = headers.newBuilder()
            .apply { if (tag.isNotEmpty()) set(TAG_HEADER, tag) }
            .build()
        val q = query.trim()
        if (q.isNotEmpty()) {
            val form = FormBody.Builder()
                .add("search", q)
                .add("action", "search")
                .add("json", "true")
                .build()
            return POST("$baseUrl/search.php", requestHeaders, form)
        }
        return GET("$baseUrl/idols/", requestHeaders)
    }

    override fun searchMangaParse(response: Response): MangasPage {
        val mangas = if (response.request.url.encodedPath.endsWith("/search.php")) {
            parseSearchResponse(response, response.request.header(TAG_HEADER).orEmpty())
        } else {
            parseAzList(response.asJsoup())
        }
        return MangasPage(mangas, false)
    }

    private fun parseSearchResponse(response: Response, tag: String): List<SManga> {
        val root = try {
            JSONArray(response.body?.string().orEmpty())
        } catch (e: JSONException) {
            return emptyList()
        }
        val result = LinkedHashMap<String, SManga>()
        for (i in 0 until root.length()) {
            val obj = root.optJSONObject(i) ?: continue
            val idolPath = idolPathFromHref(obj.optString("link")) ?: continue
            val shortName = obj.optString("name").trim()
            val displayName = obj.optString("display_name").trim()
            val title = (if (tag.isEmpty()) displayName.ifEmpty { shortName } else shortName.ifEmpty { displayName })
                .ifEmpty { idolPath.trim('/').substringAfterLast('/') }
            val thumb = absUrl(obj.optString("img")).takeIf { it.isNotEmpty() }
            val manga = SManga.create().apply {
                url = if (tag.isEmpty()) idolPath else tagPath(idolPath, tag)
                this.title = if (tag.isEmpty()) title else "$title: $tag"
                thumbnail_url = thumb
            }
            result.putIfAbsent(manga.url, manga)
        }
        return result.values.toList()
    }

    private fun parseAzList(doc: Document): List<SManga> {
        val result = LinkedHashMap<String, SManga>()
        doc.select("div.letter-section a[href]").forEach { a ->
            val idolPath = idolPathFromHref(a.attr("href")) ?: return@forEach
            val manga = SManga.create().apply {
                url = idolPath
                title = a.text().trim().ifEmpty { idolPath.trim('/').substringAfterLast('/') }
            }
            result.putIfAbsent(manga.url, manga)
        }
        return result.values.toList()
    }

    private fun tagPath(idolPath: String, tag: String): String {
        val slug = idolPath.trim('/').substringAfterLast('/')
        return "/tag/$slug/$tag/"
    }

    // ---------- Manga details (idol page and tag page) ----------

    override fun mangaDetailsRequest(manga: SManga): Request = GET(getMangaUrl(manga), headers)

    override fun mangaDetailsParse(response: Response): SManga {
        val doc = response.asJsoup()
        val path = toPath(response.request.url.toString())
        return SManga.create().apply {
            url = path
            title = doc.selectFirst("a.title")?.text()?.trim()?.takeIf { it.isNotEmpty() }
                ?: doc.selectFirst("div.title")?.text()?.trim()?.takeIf { it.isNotEmpty() }
                ?: path.trim('/').substringAfterLast('/')
            description = doc.selectFirst("div.cat-body p.card-text")?.text()?.trim()
                ?.takeIf { it.isNotEmpty() }
            thumbnail_url = (doc.selectFirst("img.cat-image") ?: doc.selectFirst("img.cat-mini-image"))
                ?.let { it.attr("src").trim().ifEmpty { it.attr("data-src").trim() } }
                ?.takeIf { it.isNotEmpty() }
                ?.let(::absUrl)
            genre = collectGenres(doc).takeIf { it.isNotEmpty() }
            status = SManga.COMPLETED
        }
    }

    private fun collectGenres(doc: Document): String =
        doc.select("div.nav-gallery-tags a.dropdown-item")
            .mapNotNull { el ->
                val tag = el.text().trim()
                if (tag.isEmpty() || tag.equals("all", ignoreCase = true)) null else tag
            }
            .distinctBy { it.lowercase(Locale.US) }
            .take(MAX_GENRES)
            .joinToString(", ")

    // ---------- Chapters (posts) ----------

    override fun fetchChapterList(manga: SManga): Observable<List<SChapter>> =
        Observable.fromCallable { fetchAllChapters(manga.url) }

    override suspend fun getChapterList(manga: SManga): List<SChapter> = fetchAllChapters(manga.url)

    override fun chapterListRequest(manga: SManga): Request = GET(getMangaUrl(manga), headers)

    override fun chapterListParse(response: Response): List<SChapter> = parseArticles(response.asJsoup())

    private fun fetchAllChapters(rawUrl: String): List<SChapter> {
        val path = toPath(rawUrl)
        val chapters = LinkedHashMap<String, SChapter>()
        var page = 1
        var lastPage = 1
        while (page <= MAX_CHAPTER_PAGES) {
            val url = listingUrl(path, page)
            val doc = client.newCall(GET(url, headers)).execute().use { response ->
                if (!response.isSuccessful) {
                    if (page == 1) throw IllegalStateException("IdolFap: HTTP ${response.code} for $url")
                    null
                } else {
                    response.asJsoup()
                }
            }
            if (doc == null) return chapters.values.toList()
            if (page == 1) lastPage = parseLastPage(doc) ?: 1
            val items = parseArticles(doc)
            if (items.isEmpty()) return chapters.values.toList()
            items.forEach { chapters.putIfAbsent(it.url, it) }
            if (page >= lastPage) break
            page++
        }
        return chapters.values.toList()
    }

    private fun listingUrl(path: String, page: Int): String {
        val base = path.trimEnd('/')
        return if (page <= 1) "$baseUrl$base/" else "$baseUrl$base/page/$page/"
    }

    private fun parseArticles(doc: Document): List<SChapter> {
        val result = LinkedHashMap<String, SChapter>()
        doc.select("article.post[data-id]").forEach { article ->
            val chapter = articleToChapter(article) ?: return@forEach
            result.putIfAbsent(chapter.url, chapter)
        }
        return result.values.toList()
    }

    private fun articleToChapter(article: Element): SChapter? {
        val titleLink = article.selectFirst("div.post-details-left a")
        val id = article.attr("data-id").trim().ifEmpty {
            POST_ID_PATTERN.find(titleLink?.attr("href").orEmpty())?.groupValues?.get(1).orEmpty()
        }
        if (id.isEmpty()) return null

        val postPath = titleLink?.attr("href")?.trim()?.let(::toPath)
            ?.takeIf { POST_URL_PATTERN.matches(it) }
            ?: "/post/$id/"
        val title = titleLink?.text()?.trim()?.takeIf { it.isNotEmpty() } ?: "Post $id"

        val detailsRight = article.selectFirst("div.post-details-right")
        val isVideo = detailsRight?.selectFirst("i.icon-video") != null
        val imageCount = if (isVideo) null else detailsRight?.selectFirst("span.post-details-set")?.ownText()?.trim()?.toIntOrNull()

        val thumb = article.selectFirst("img")
            ?.let { it.attr("data-src").trim().ifEmpty { it.attr("src").trim() } }
            ?.takeIf { it.isNotEmpty() }
            ?.let(::absUrl)
        val date = parseDate(article.selectFirst("div.post-date[data-date]")?.attr("data-date"))

        return SChapter.create().apply {
            url = postPath
            name = buildChapterName(title, imageCount, isVideo, thumb)
            chapter_number = 0f
            date_upload = date
        }
    }

    private fun buildChapterName(title: String, imageCount: Int?, isVideo: Boolean, thumb: String?): String {
        if (isVideo) {
            val videoUrl = thumb?.let(::videoUrlFromThumb)
            return if (videoUrl != null) {
                "$title (video) \u2014 Open in WebView: $videoUrl"
            } else {
                "$title (video)"
            }
        }
        return if (imageCount != null && imageCount > 0) "$title ($imageCount images)" else title
    }

    // ---------- Pages (post detail) ----------

    override fun pageListRequest(chapter: SChapter): Request = GET(getChapterUrl(chapter), headers)

    override fun pageListParse(response: Response): List<Page> {
        val doc = response.asJsoup()

        val images = doc.select("a.post-media-item[href]")
            .mapNotNull { a ->
                val href = a.attr("href").trim()
                if (href.isEmpty() || !href.contains("/files/src/")) return@mapNotNull null
                val lower = href.lowercase(Locale.US)
                if (lower.endsWith(".mp4") || lower.endsWith(".webm") || lower.endsWith(".mov")) return@mapNotNull null
                absUrl(href).takeIf { it.isNotEmpty() }
            }
            .distinct()
        if (images.isNotEmpty()) {
            return images.mapIndexed { index, url -> Page(index, url, url) }
        }

        val video = doc.selectFirst("video.post-video") ?: return emptyList()
        val videoSrc = video.attr("src").trim()
            .ifEmpty { video.selectFirst("source[src]")?.attr("src")?.trim().orEmpty() }
        val poster = video.attr("data-poster").trim()
            .takeIf { it.isNotEmpty() }
            ?.let(::absUrl)
            ?: thumbFromVideoUrl(absUrl(videoSrc))
        if (poster.isNullOrEmpty()) return emptyList()
        return listOf(Page(0, absUrl(videoSrc).ifEmpty { poster }, poster))
    }

    override fun imageUrlParse(response: Response): String = response.request.url.toString()

    // ---------- URLs ----------

    override fun getMangaUrl(manga: SManga): String = "$baseUrl${toPath(manga.url)}"

    override fun getChapterUrl(chapter: SChapter): String = "$baseUrl${toPath(chapter.url)}"

    // ---------- Helpers ----------

    private fun hasNextPage(doc: Document): Boolean =
        doc.selectFirst("div.page-pagination a[aria-label=Next]") != null

    private fun parseLastPage(doc: Document): Int? {
        val href = doc.selectFirst("div.page-pagination a[aria-label=Next]")?.attr("href") ?: return null
        return PAGE_PATTERN.find(href)?.groupValues?.get(1)?.toIntOrNull()
    }

    private fun idolPathFromHref(raw: String): String? {
        val path = toPath(raw)
        if (!path.startsWith("/idols/")) return null
        val slug = path.removePrefix("/idols/").trim('/')
        if (slug.isEmpty() || slug.contains('/')) return null
        return "/idols/$slug/"
    }

    private fun toPath(raw: String): String {
        val value = raw.trim()
        val path = when {
            value.startsWith(baseUrl) -> value.removePrefix(baseUrl)
            value.startsWith("http://") || value.startsWith("https://") -> "/" + value.substringAfter("://").substringAfter('/')
            else -> value
        }
        val withSlash = if (path.startsWith("/")) path else "/$path"
        return withSlash.ifEmpty { "/" }
    }

    private fun absUrl(raw: String): String {
        val value = raw.trim()
        return when {
            value.isEmpty() -> ""
            value.startsWith("http://") || value.startsWith("https://") -> value
            value.startsWith("//") -> "https:$value"
            value.startsWith("/") -> "$baseUrl$value"
            else -> "$baseUrl/$value"
        }
    }

    private fun videoUrlFromThumb(thumbUrl: String): String? {
        val match = THUMB_PATTERN.find(thumbUrl) ?: return null
        return "$baseUrl/files/src/${match.groupValues[1]}-${match.groupValues[2]}.mp4"
    }

    private fun thumbFromVideoUrl(videoUrl: String): String? {
        val match = VIDEO_PATTERN.find(videoUrl) ?: return null
        return "$baseUrl/files/thumb/${match.groupValues[1]}-${match.groupValues[2]}.jpg"
    }

    private fun parseDate(raw: String?): Long {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return 0L
        return try {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(value)?.time ?: 0L
        } catch (e: Exception) {
            0L
        }
    }

    private fun FilterList.selectedTag(): String {
        val filter = firstOrNull { it is TagFilter } as? TagFilter ?: return ""
        val value = filter.values.getOrNull(filter.state) ?: return ""
        return if (value.equals("all", ignoreCase = true)) "" else value
    }

    private class TagFilter : Filter.Select<String>("Tag", TAG_VALUES)

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        private const val ACCEPT =
            "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8"
        private const val TAG_HEADER = "X-IdolFap-Tag"
        private const val MAX_GENRES = 40
        private const val MAX_CHAPTER_PAGES = 2000

        private val TAG_VALUES = arrayOf(
            "all", "softcore", "nude", "solo", "fuck", "anal", "group", "interracial",
            "bukkake", "hardcore", "public", "idols", "handjob", "titjob", "blowjob",
            "footjob", "av", "tied", "creampie", "shemale", "lesbian", "big", "ahegao",
            "premium",
        )

        private val PAGE_PATTERN = Regex("/page/(\\d+)/?$")
        private val POST_ID_PATTERN = Regex("/post/(\\d+)/?")
        private val POST_URL_PATTERN = Regex("^/post/\\d+/?$")
        private val THUMB_PATTERN = Regex("/files/thumb/(\\d+)-([0-9a-fA-F]+)\\.(?:jpe?g|png|webp)$")
        private val VIDEO_PATTERN = Regex("/files/src/(\\d+)-([0-9a-fA-F]+)\\.(?:mp4|webm|mov)$")
    }
}
