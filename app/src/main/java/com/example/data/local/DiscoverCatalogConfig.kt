package com.example.data.local

enum class DiscoverProvider(val label: String) {
    CINEMETA("Cinemeta"),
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

    const val NUVIO_TRENDING = "nuvio_trending"
    const val NUVIO_AIRING_TODAY = "nuvio_airing_today"
    const val NUVIO_NETFLIX = "nuvio_netflix"
    const val NUVIO_HBO_APPLE = "nuvio_hbo_apple"
    const val NUVIO_SCIFI_THRILLER = "nuvio_scifi_thriller"

    val allOptions: List<DiscoverCatalogOption> = listOf(
        // Cinemeta (Stremio v3-cinemeta.strem.io)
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

        // Nuvio (Trending, Streaming Networks, Airing, Genre Gems)
        DiscoverCatalogOption(
            id = NUVIO_TRENDING,
            provider = DiscoverProvider.NUVIO,
            titleTr = "Haftanın Trendleri",
            titleEn = "Trending This Week",
            defaultEnabled = true
        ),
        DiscoverCatalogOption(
            id = NUVIO_AIRING_TODAY,
            provider = DiscoverProvider.NUVIO,
            titleTr = "Bugün Yayınlanan Bölümler",
            titleEn = "Airing Today",
            defaultEnabled = true
        ),
        DiscoverCatalogOption(
            id = NUVIO_NETFLIX,
            provider = DiscoverProvider.NUVIO,
            titleTr = "Netflix Seçkisi",
            titleEn = "Netflix Picks",
            defaultEnabled = true
        ),
        DiscoverCatalogOption(
            id = NUVIO_HBO_APPLE,
            provider = DiscoverProvider.NUVIO,
            titleTr = "HBO & Apple TV+",
            titleEn = "HBO & Apple TV+",
            defaultEnabled = true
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
