package com.example.data.network

import com.example.data.local.DiscoverProvider
import com.example.data.local.MediaItemEntity
import org.json.JSONArray

data class EpisodeInfo(
    val id: Int,
    val season: Int,
    val number: Int,
    val name: String,
    val airdate: String,
    val imageUrl: String = "",
    val summary: String = "",
    val runtime: Int? = null,
    val rating: Double? = null
) {
    val code: String
        get() = "S%02dE%02d".format(season, number)
}

data class SeasonInfo(
    val id: Int,
    val number: Int,
    val name: String = "",
    val episodeCount: Int = 0,
    val premiereDate: String = "",
    val endDate: String = "",
    val imageUrl: String = "",
    val summary: String = ""
)

data class CreditPerson(
    val name: String,
    val role: String = "",
    val isDirector: Boolean = false,
    val imageUrl: String = ""
)

data class SeriesDetailData(
    val media: MediaItemEntity,
    val networkName: String = "",
    val status: String = "",
    val seasons: List<SeasonInfo> = emptyList(),
    val episodes: List<EpisodeInfo> = emptyList(),
    val tmdbId: Int? = null,
    val backdropUrl: String = "",
    val directors: List<CreditPerson> = emptyList(),
    val cast: List<CreditPerson> = emptyList()
)

fun resolveMetahubBackdropUrl(imdbId: String?): String {
    val clean = imdbId?.trim().orEmpty()
    return if (clean.startsWith("tt", ignoreCase = true) && clean.length >= 7) {
        "https://images.metahub.space/background/medium/$clean/img"
    } else {
        ""
    }
}

data class AiringTodayItem(
    val id: String,
    val showTitle: String,
    val episodeCode: String,
    val episodeTitle: String,
    val posterUrl: String,
    val networkName: String,
    val imdbId: String?,
    val tvmazeId: Int?,
    val season: Int = 1,
    val number: Int = 1
)

data class DiscoverRow(
    val id: String,
    val provider: DiscoverProvider,
    val titleTr: String,
    val titleEn: String,
    val items: List<MediaItemEntity> = emptyList()
)

data class DiscoverCatalog(
    val rows: List<DiscoverRow> = emptyList(),
    val airingToday: List<AiringTodayItem> = emptyList()
) {
    val allItems: List<MediaItemEntity>
        get() = rows.flatMap { it.items }
}

data class TmdbEpisodeLocalization(
    val number: Int,
    val name: String,
    val overview: String
)

internal data class TmdbShowLocalization(
    val tmdbId: Int,
    val title: String,
    val overview: String,
    val seasonOverviews: Map<Int, Pair<String, String>>,
    val backdropUrl: String = "",
    val directors: List<CreditPerson> = emptyList(),
    val cast: List<CreditPerson> = emptyList()
)

internal fun mapTmdbGenreIds(arr: JSONArray?, preferTurkish: Boolean): String {
    if (arr == null || arr.length() == 0) return ""
    val trMap = mapOf(
        28 to "Aksiyon", 12 to "Macera", 16 to "Animasyon", 35 to "Komedi",
        80 to "Suç", 99 to "Belgesel", 18 to "Dram", 10751 to "Aile",
        14 to "Fantastik", 36 to "Tarih", 27 to "Korku", 10402 to "Müzik",
        9648 to "Gizem", 10749 to "Romantik", 878 to "Bilim Kurgu",
        53 to "Gerilim", 10752 to "Savaş", 37 to "Western",
        10759 to "Aksiyon & Macera", 10765 to "Bilim Kurgu & Fantastik",
        10768 to "Savaş & Politik"
    )
    val enMap = mapOf(
        28 to "Action", 12 to "Adventure", 16 to "Animation", 35 to "Comedy",
        80 to "Crime", 99 to "Documentary", 18 to "Drama", 10751 to "Family",
        14 to "Fantasy", 36 to "History", 27 to "Horror", 10402 to "Music",
        9648 to "Mystery", 10749 to "Romance", 878 to "Sci-Fi",
        53 to "Thriller", 10752 to "War", 37 to "Western",
        10759 to "Action & Adventure", 10765 to "Sci-Fi & Fantasy",
        10768 to "War & Politics"
    )
    val lookup = if (preferTurkish) trMap else enMap
    return (0 until arr.length())
        .mapNotNull { lookup[arr.optInt(it)] }
        .distinct()
        .take(3)
        .joinToString(", ")
}
