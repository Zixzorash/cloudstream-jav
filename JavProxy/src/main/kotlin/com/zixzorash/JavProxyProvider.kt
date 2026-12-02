package com.zixzorash

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.json.JSONObject
import java.net.URLEncoder

class JavProxyProvider : MainAPI() {
    override var mainUrl = "https://jav-proxy2.champza55-feb.workers.dev"
    override var name = "JAV-TH VOD"
    override val hasMainPage = true
    override var lang = "th"
    override val supportedTypes = setOf(TvType.Movie)

    override val mainPage = mainPageOf(
        "$mainUrl/catalog/movie/jav_th_catalog" to "JAV ซับไทยทั้งหมด"
    )

    // 1. หน้าแรก (ดึงรายการหนังทีละ 100 เรื่องตามระบบ skip ของ Worker)
    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val skip = (page - 1) * 100
        val url = "${request.data}/skip=$skip.json"
        val res = app.get(url).text
        val metas = JSONObject(res).optJSONArray("metas") ?: return newHomePageResponse(request.name, emptyList())

        val items = mutableListOf<SearchResponse>()
        for (i in 0 until metas.length()) {
            val item = metas.getJSONObject(i)
            val id = item.getString("id")
            val title = item.getString("name")
            val poster = item.optString("poster", "")

            items.add(
                newMovieSearchResponse(title, id, TvType.Movie) {
                    this.posterUrl = poster
                }
            )
        }
        return newHomePageResponse(
            list = HomePageList(request.name, items, isHorizontalImages = true),
            hasNext = items.size >= 100
        )
    }

    // 2. ระบบค้นหา (ส่งคำค้นหาไปที่ Worker)
    override suspend fun search(query: String): List<SearchResponse> {
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val url = "$mainUrl/catalog/movie/jav_th_catalog/search=$encodedQuery.json"
        val res = app.get(url).text
        val metas = JSONObject(res).optJSONArray("metas") ?: return emptyList()

        val results = mutableListOf<SearchResponse>()
        for (i in 0 until metas.length()) {
            val item = metas.getJSONObject(i)
            results.add(
                newMovieSearchResponse(item.getString("name"), item.getString("id"), TvType.Movie) {
                    this.posterUrl = item.optString("poster", "")
                }
            )
        }
        return results
    }

    // 3. หน้าข้อมูลหนัง (Meta)
    override suspend fun load(url: String): LoadResponse {
        val id = url.substringAfterLast("/")
        val res = app.get("$mainUrl/meta/movie/$id.json").text
        val meta = JSONObject(res).getJSONObject("meta")

        val title = meta.getString("name")
        val poster = meta.optString("poster", "")
        val plot = meta.optString("description", "")
        val genresArr = meta.optJSONArray("genres")
        val tags = mutableListOf<String>()
        if (genresArr != null) {
            for (i in 0 until genresArr.length()) {
                tags.add(genresArr.getString(i))
            }
        }

        return newMovieLoadResponse(title, id, TvType.Movie, id) {
            this.posterUrl = poster
            this.backgroundPosterUrl = poster
            this.plot = plot
            this.tags = tags
        }
    }

    // 4. ดึงลิงก์สตรีม (Proxy + Direct) และซับไทย
    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val id = data.substringAfterLast("/")
        val res = app.get("$mainUrl/stream/movie/$id.json").text
        val streams = JSONObject(res).optJSONArray("streams") ?: return false

        var addedSub = false

        for (i in 0 until streams.length()) {
            val stream = streams.getJSONObject(i)
            val sourceName = stream.optString("name", "Server")
            val sourceTitle = stream.optString("title", "")
            val streamUrl = stream.getString("url")

            // ดึงซับไทย (ถ้ามี)
            if (!addedSub) {
                val subs = stream.optJSONArray("subtitles")
                if (subs != null && subs.length() > 0) {
                    val subUrl = subs.getJSONObject(0).optString("url", "")
                    if (subUrl.isNotEmpty()) {
                        subtitleCallback.invoke(SubtitleFile("ไทย (Thai)", subUrl))
                        addedSub = true
                    }
                }
            }

            // ส่งลิงก์ให้ตัวเล่นวิดีโอของ CloudStream / AnantPlay
            callback.invoke(
                newExtractorLink(
                    source = "$sourceName - $sourceTitle",
                    name = "$sourceName ($sourceTitle)",
                    url = streamUrl,
                    type = if (streamUrl.contains(".m3u8")) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO
                ) {
                    this.referer = mainUrl
                    this.quality = Qualities.Unknown.value
                }
            )
        }
        return true
    }
}
