package com.example.ui.screens

internal data class GameMediaCandidate(
    val title: String,
    val originalTitle: String = "",
    val posterUrl: String = "",
    val year: String = "",
    val mediaType: String = "TV",
    val genresCsv: String = "",
    val rating: Double? = null
)

internal val fallbackRatedPool = listOf(
    GameMediaCandidate("Breaking Bad", posterUrl = "https://images.metahub.space/poster/medium/tt0903747/img", year = "2008", mediaType = "TV", genresCsv = "Suç, Dram", rating = 9.5),
    GameMediaCandidate("Chernobyl", posterUrl = "https://images.metahub.space/poster/medium/tt7366338/img", year = "2019", mediaType = "TV", genresCsv = "Tarih, Dram", rating = 9.3),
    GameMediaCandidate("The Sopranos", posterUrl = "https://images.metahub.space/poster/medium/tt0141842/img", year = "1999", mediaType = "TV", genresCsv = "Suç, Dram", rating = 9.2),
    GameMediaCandidate("Better Call Saul", posterUrl = "https://images.metahub.space/poster/medium/tt3032476/img", year = "2015", mediaType = "TV", genresCsv = "Suç, Dram", rating = 9.0),
    GameMediaCandidate("Şahsiyet", posterUrl = "https://images.metahub.space/poster/medium/tt7920978/img", year = "2018", mediaType = "TV", genresCsv = "Suç, Dram", rating = 9.0),
    GameMediaCandidate("Gibi", posterUrl = "https://images.metahub.space/poster/medium/tt13675832/img", year = "2021", mediaType = "TV", genresCsv = "Komedi", rating = 9.0),
    GameMediaCandidate("True Detective", posterUrl = "https://images.metahub.space/poster/medium/tt2356777/img", year = "2014", mediaType = "TV", genresCsv = "Suç, Gizem", rating = 8.9),
    GameMediaCandidate("Succession", posterUrl = "https://images.metahub.space/poster/medium/tt7660850/img", year = "2018", mediaType = "TV", genresCsv = "Dram", rating = 8.8),
    GameMediaCandidate("Inception", posterUrl = "https://images.metahub.space/poster/medium/tt1375666/img", year = "2010", mediaType = "MOVIE", genresCsv = "Bilim Kurgu, Aksiyon", rating = 8.8),
    GameMediaCandidate("Interstellar", posterUrl = "https://images.metahub.space/poster/medium/tt0816692/img", year = "2014", mediaType = "MOVIE", genresCsv = "Bilim Kurgu, Dram", rating = 8.7),
    GameMediaCandidate("Dark", posterUrl = "https://images.metahub.space/poster/medium/tt5753856/img", year = "2017", mediaType = "TV", genresCsv = "Bilim Kurgu, Gizem", rating = 8.7),
    GameMediaCandidate("The Last of Us", posterUrl = "https://images.metahub.space/poster/medium/tt3581920/img", year = "2023", mediaType = "TV", genresCsv = "Dram, Aksiyon", rating = 8.7),
    GameMediaCandidate("Severance", posterUrl = "https://images.metahub.space/poster/medium/tt11280740/img", year = "2022", mediaType = "TV", genresCsv = "Bilim Kurgu, Gerilim", rating = 8.7),
    GameMediaCandidate("Shogun", posterUrl = "https://images.metahub.space/poster/medium/tt2788316/img", year = "2024", mediaType = "TV", genresCsv = "Tarih, Dram", rating = 8.6),
    GameMediaCandidate("The Bear", posterUrl = "https://images.metahub.space/poster/medium/tt14452776/img", year = "2022", mediaType = "TV", genresCsv = "Dram, Komedi", rating = 8.6),
    GameMediaCandidate("Black Mirror", posterUrl = "https://images.metahub.space/poster/medium/tt2085059/img", year = "2011", mediaType = "TV", genresCsv = "Bilim Kurgu, Gerilim", rating = 8.7),
    GameMediaCandidate("Parasite", posterUrl = "https://images.metahub.space/poster/medium/tt6751668/img", year = "2019", mediaType = "MOVIE", genresCsv = "Gerilim, Dram", rating = 8.5),
    GameMediaCandidate("Whiplash", posterUrl = "https://images.metahub.space/poster/medium/tt2582802/img", year = "2014", mediaType = "MOVIE", genresCsv = "Müzik, Dram", rating = 8.5),
    GameMediaCandidate("The Prestige", posterUrl = "https://images.metahub.space/poster/medium/tt0482571/img", year = "2006", mediaType = "MOVIE", genresCsv = "Gizem, Dram", rating = 8.5),
    GameMediaCandidate("Dune: Part Two", posterUrl = "https://images.metahub.space/poster/medium/tt15239678/img", year = "2024", mediaType = "MOVIE", genresCsv = "Bilim Kurgu, Macera", rating = 8.5),
    GameMediaCandidate("Oppenheimer", posterUrl = "https://images.metahub.space/poster/medium/tt15398776/img", year = "2023", mediaType = "MOVIE", genresCsv = "Biyografi, Dram", rating = 8.3),
    GameMediaCandidate("Shutter Island", posterUrl = "https://images.metahub.space/poster/medium/tt1130884/img", year = "2010", mediaType = "MOVIE", genresCsv = "Gizem, Gerilim", rating = 8.2),
    GameMediaCandidate("Prens", posterUrl = "https://images.metahub.space/poster/medium/tt16409644/img", year = "2023", mediaType = "TV", genresCsv = "Komedi, Tarih", rating = 8.3),
    GameMediaCandidate("Kış Uykusu", posterUrl = "https://images.metahub.space/poster/medium/tt2758880/img", year = "2014", mediaType = "MOVIE", genresCsv = "Dram", rating = 8.0),
    GameMediaCandidate("Fallout", posterUrl = "https://images.metahub.space/poster/medium/tt12637874/img", year = "2024", mediaType = "TV", genresCsv = "Bilim Kurgu, Aksiyon", rating = 8.3),
    GameMediaCandidate("Silo", posterUrl = "https://images.metahub.space/poster/medium/tt14688458/img", year = "2023", mediaType = "TV", genresCsv = "Bilim Kurgu, Dram", rating = 8.1),
    GameMediaCandidate("The White Lotus", posterUrl = "https://images.metahub.space/poster/medium/tt13406094/img", year = "2021", mediaType = "TV", genresCsv = "Komedi, Dram", rating = 8.0)
)

internal fun redactTitleInQuote(text: String, title: String, originalTitle: String = ""): String {
    var result = text
    val phrases = buildList {
        if (title.trim().length >= 3) add(title.trim())
        if (originalTitle.trim().length >= 3 && !originalTitle.equals(title, ignoreCase = true)) {
            add(originalTitle.trim())
        }
        title.split(Regex("[\\s:–\\-]+"))
            .map { it.trim() }
            .filter { it.length >= 5 }
            .forEach { add(it) }
    }.distinctBy { it.lowercase() }.sortedByDescending { it.length }

    for (phrase in phrases) {
        val pattern = Regex("(?iu)(?<![\\p{L}\\p{N}])${Regex.escape(phrase)}(?![\\p{L}\\p{N}])")
        result = result.replace(pattern, "██████")
    }
    return result
}
