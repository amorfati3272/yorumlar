package com.example.data.local

enum class DiscoverProvider(val label: String) {
    CINEMETA("Cinemeta"),
    TRAKT("Trakt"),
    LETTERBOXD("Letterboxd"),
    NUVIO("Nuvio")
}

data class DiscoverCatalogOption(
    val id: String,
    val provider: DiscoverProvider,
    val titleTr: String,
    val titleEn: String,
    val defaultEnabled: Boolean
)

object DiscoverCatalogRegistry {
    const val CINEMETA_TOP_SERIES = "cinemeta_top_series"
    const val CINEMETA_TOP_MOVIES = "cinemeta_top_movies"
    const val CINEMETA_IMDB_SERIES = "cinemeta_imdb_series"
    const val CINEMETA_IMDB_MOVIES = "cinemeta_imdb_movies"
    const val CINEMETA_NEW_SERIES = "cinemeta_new_series"
    const val CINEMETA_NEW_MOVIES = "cinemeta_new_movies"

    const val TRAKT_TRENDING_SHOWS = "trakt_trending_shows"
    const val TRAKT_TRENDING_MOVIES = "trakt_trending_movies"

    const val LETTERBOXD_POPULAR_FILMS = "letterboxd_popular_films"
    const val LETTERBOXD_TOP_RATED = "letterboxd_top_rated"

    const val NUVIO_TRENDING = "nuvio_trending"
    const val NUVIO_AIRING_TODAY = "nuvio_airing_today"
    const val NUVIO_NETFLIX = "nuvio_netflix"
    const val NUVIO_HBO_APPLE = "nuvio_hbo_apple"
    const val NUVIO_SCIFI_THRILLER = "nuvio_scifi_thriller"

    val allOptions: List<DiscoverCatalogOption> = listOf(
        // Cinemeta (Default active)
        DiscoverCatalogOption(
            id = CINEMETA_TOP_SERIES,
            provider = DiscoverProvider.CINEMETA,
            titleTr = "Popüler Diziler",
            titleEn = "Top Series",
            defaultEnabled = true
        ),
        DiscoverCatalogOption(
            id = CINEMETA_TOP_MOVIES,
            provider = DiscoverProvider.CINEMETA,
            titleTr = "Popüler Filmler",
            titleEn = "Top Movies",
            defaultEnabled = true
        ),
        DiscoverCatalogOption(
            id = CINEMETA_IMDB_SERIES,
            provider = DiscoverProvider.CINEMETA,
            titleTr = "IMDb En İyi Diziler",
            titleEn = "IMDb Top Series",
            defaultEnabled = true
        ),
        DiscoverCatalogOption(
            id = CINEMETA_IMDB_MOVIES,
            provider = DiscoverProvider.CINEMETA,
            titleTr = "IMDb En İyi Filmler",
            titleEn = "IMDb Top Movies",
            defaultEnabled = true
        ),
        DiscoverCatalogOption(
            id = CINEMETA_NEW_SERIES,
            provider = DiscoverProvider.CINEMETA,
            titleTr = "Yeni Çıkan Diziler",
            titleEn = "New Series",
            defaultEnabled = false
        ),
        DiscoverCatalogOption(
            id = CINEMETA_NEW_MOVIES,
            provider = DiscoverProvider.CINEMETA,
            titleTr = "Yeni Çıkan Filmler",
            titleEn = "New Movies",
            defaultEnabled = false
        ),

        // Trakt (Optional)
        DiscoverCatalogOption(
            id = TRAKT_TRENDING_SHOWS,
            provider = DiscoverProvider.TRAKT,
            titleTr = "Trakt Trend Diziler",
            titleEn = "Trakt Trending Shows",
            defaultEnabled = false
        ),
        DiscoverCatalogOption(
            id = TRAKT_TRENDING_MOVIES,
            provider = DiscoverProvider.TRAKT,
            titleTr = "Trakt Trend Filmler",
            titleEn = "Trakt Trending Movies",
            defaultEnabled = false
        ),

        // Letterboxd (Optional)
        DiscoverCatalogOption(
            id = LETTERBOXD_POPULAR_FILMS,
            provider = DiscoverProvider.LETTERBOXD,
            titleTr = "Letterboxd Popüler Filmler",
            titleEn = "Letterboxd Popular Films",
            defaultEnabled = false
        ),
        DiscoverCatalogOption(
            id = LETTERBOXD_TOP_RATED,
            provider = DiscoverProvider.LETTERBOXD,
            titleTr = "Letterboxd En Çok Beğenilenler",
            titleEn = "Letterboxd Top Rated",
            defaultEnabled = false
        ),

        // Nuvio (Optional)
        DiscoverCatalogOption(
            id = NUVIO_TRENDING,
            provider = DiscoverProvider.NUVIO,
            titleTr = "Haftanın Trendleri",
            titleEn = "Trending This Week",
            defaultEnabled = false
        ),
        DiscoverCatalogOption(
            id = NUVIO_AIRING_TODAY,
            provider = DiscoverProvider.NUVIO,
            titleTr = "Bugün Yayınlanan Bölümler",
            titleEn = "Airing Today",
            defaultEnabled = false
        ),
        DiscoverCatalogOption(
            id = NUVIO_NETFLIX,
            provider = DiscoverProvider.NUVIO,
            titleTr = "Netflix Seçkisi",
            titleEn = "Netflix Picks",
            defaultEnabled = false
        ),
        DiscoverCatalogOption(
            id = NUVIO_HBO_APPLE,
            provider = DiscoverProvider.NUVIO,
            titleTr = "HBO & Apple TV+",
            titleEn = "HBO & Apple TV+",
            defaultEnabled = false
        ),
        DiscoverCatalogOption(
            id = NUVIO_SCIFI_THRILLER,
            provider = DiscoverProvider.NUVIO,
            titleTr = "Bilim Kurgu & Gerilim",
            titleEn = "Sci-Fi & Thriller",
            defaultEnabled = false
        )
    )

    val defaultEnabledIds: Set<String> = allOptions.filter { it.defaultEnabled }.map { it.id }.toSet()
}
