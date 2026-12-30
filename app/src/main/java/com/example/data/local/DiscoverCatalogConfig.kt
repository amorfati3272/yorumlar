package com.example.data.local

enum class DiscoverProvider(val label: String) {
    TMDB("TMDB"),
    CINEMETA("Cinemeta"),
    TVMAZE("TVMaze")
}

data class DiscoverCatalogOption(
    val id: String,
    val titleTr: String,
    val titleEn: String,
    val subtitleTr: String,
    val subtitleEn: String,
    val defaultEnabled: Boolean
)

object DiscoverCatalogRegistry {
    const val TRENDING = "catalog_trending"
    const val POPULAR_SERIES = "catalog_popular_series"
    const val POPULAR_MOVIES = "catalog_popular_movies"
    const val TOP_RATED = "catalog_top_rated"
    const val NEW_RELEASES = "catalog_new_releases"
    const val AIRING_TODAY = "catalog_airing_today"
    const val STREAMING_PICKS = "catalog_streaming_picks"

    val allOptions: List<DiscoverCatalogOption> = listOf(
        DiscoverCatalogOption(
            id = TRENDING,
            titleTr = "Haftanın Trendleri",
            titleEn = "Trending This Week",
            subtitleTr = "En çok konuşulan dizi ve filmler",
            subtitleEn = "Most talked-about shows & movies",
            defaultEnabled = true
        ),
        DiscoverCatalogOption(
            id = POPULAR_SERIES,
            titleTr = "Popüler Diziler",
            titleEn = "Popular Series",
            subtitleTr = "Güncel popüler yabancı diziler",
            subtitleEn = "Top trending TV series",
            defaultEnabled = true
        ),
        DiscoverCatalogOption(
            id = POPULAR_MOVIES,
            titleTr = "Popüler Filmler",
            titleEn = "Popular Movies",
            subtitleTr = "Öne çıkan güncel filmler",
            subtitleEn = "Most popular movies right now",
            defaultEnabled = true
        ),
        DiscoverCatalogOption(
            id = TOP_RATED,
            titleTr = "En Yüksek Puanlılar",
            titleEn = "Top Rated",
            subtitleTr = "IMDb ve TMDB en iyileri",
            subtitleEn = "Highest rated classics & hits",
            defaultEnabled = true
        ),
        DiscoverCatalogOption(
            id = NEW_RELEASES,
            titleTr = "Yeni Çıkanlar",
            titleEn = "New Releases",
            subtitleTr = "Vizyondaki ve yeni yayınlananlar",
            subtitleEn = "Fresh releases & on-the-air shows",
            defaultEnabled = true
        ),
        DiscoverCatalogOption(
            id = AIRING_TODAY,
            titleTr = "Bugün Yayınlananlar",
            titleEn = "Airing Today",
            subtitleTr = "Günün yeni dizi bölümleri",
            subtitleEn = "Today's new TV episodes",
            defaultEnabled = true
        ),
        DiscoverCatalogOption(
            id = STREAMING_PICKS,
            titleTr = "Platform Seçkisi",
            titleEn = "Streaming Picks",
            subtitleTr = "Netflix, Max, Disney+, Apple TV+",
            subtitleEn = "Netflix, Max, Disney+, Apple TV+",
            defaultEnabled = false
        )
    )

    val defaultEnabledIds: Set<String> = allOptions.filter { it.defaultEnabled }.map { it.id }.toSet()
    val validIds: Set<String> = allOptions.map { it.id }.toSet()
}
