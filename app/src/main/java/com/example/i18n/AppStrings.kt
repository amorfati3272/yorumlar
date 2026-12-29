package com.example.i18n

import androidx.compose.runtime.staticCompositionLocalOf

enum class AppLanguage(val code: String, val displayName: String) {
    TR("tr", "Türkçe"),
    EN("en", "English")
}

interface AppStrings {
    val appName: String
    val navDashboard: String
    val navDiscover: String
    val navLibrary: String
    val navTrends: String
    val navSettings: String
    val searchPlaceholder: String
    val episodeHint: String
    val scanComments: String
    val customLink: String
    val analyzeSentiment: String
    val analyzingSentiment: String
    val allPlatforms: String
    val allSentiments: String
    val positive: String
    val neutral: String
    val negative: String
    val commentsFound: String
    val avgScore: String
    val aiConsensusTitle: String
    val noCommentsTitle: String
    val noCommentsDesc: String
    val searchAndScanPrompt: String
    val openInSource: String
    val groupAll: String
    val groupStreaming: String
    val groupCommunity: String
    val groupCustom: String
    val discoverTitle: String
    val discoverSubtitle: String
    val discoverFeaturedBadge: String
    val discoverAiringToday: String
    val discoverTrendingShows: String
    val discoverTopMovies: String
    val discoverRefresh: String
    val discoverFilterAll: String
    val discoverFilterShows: String
    val discoverFilterMovies: String
    val discoverFilterDrama: String
    val discoverFilterSciFi: String
    val discoverFilterCrime: String
    val discoverFilterComedy: String
    val discoverAdded: String
    val discoverLoading: String
    val discoverEmpty: String
    val libraryTitle: String
    val librarySubtitle: String
    val addMedia: String
    val searchMetadataHint: String
    val metadataSourcesLabel: String
    val trackEpisodes: String
    val viewComments: String
    val trackedBadge: String
    val settingsTitle: String
    val settingsSubtitle: String
    val settingsTabSources: String
    val settingsTabGeneral: String
    val sourcesTitle: String
    val sourcesSubtitle: String
    val categoryFilter: String
    val protectionFilter: String
    val allCategories: String
    val allProtections: String
    val checkDomainsNow: String
    val checkingDomains: String
    val addCustomSource: String
    val statusActive: String
    val statusCloudflare: String
    val statusRedirected: String
    val statusOffline: String
    val solveCloudflare: String
    val clearedBadge: String
    val cfSolvingTitle: String
    val cfSolvingDesc: String
    val cfManualHint: String
    val cfToggleWebViewCd: String
    val cfClearedMessage: String
    val cfCancel: String
    val cfOpenWebView: String
    val cfHideWebView: String
    val trendsTitle: String
    val trendsSubtitle: String
    val trendsComparisonTitle: String
    val trendsHistoryTitle: String
    val trendsHistoryEmpty: String
    val totalAnalyzed: String
    val positiveRatio: String
    val domainHealth: String
    val notificationsTitle: String
    val notificationsDesc: String
    val checkIntervalLabel: String
    val languageLabel: String
    val testNotification: String
    val customLinkSheetTitle: String
    val customLinkSheetDesc: String
    val customLinkUrlHint: String
    val customLinkTitleHint: String
    val customLinkEpisodeHint: String
    val customLinkSaveAsSource: String
    val customLinkSubmit: String
    val cancel: String
    val save: String
    val delete: String
    val externalIdsLabel: String
    val episodesLabel: String
    val selectEpisode: String
    val allEpisodes: String
    val optionalKeysTitle: String
    val optionalKeysDesc: String
    val traktClientIdHint: String
    val omdbKeyHint: String
    val saveKeys: String
    val themeModeLabel: String
    val themeDark: String
    val themeLight: String
    val themeSystem: String
    val scanningStatus: String
    val domainCheckComplete: String
    val lastCheckedPrefix: String
    val latencyMs: String
    val spoilerBadge: String
    val trendingMoodLabel: String
    val aiErrorPrefix: String
    val hours1: String
    val hours6: String
    val hours12: String
    val hours24: String
    val searchSourcesHint: String
    val filtersLabel: String
    val activeCountSuffix: String
    val checkDomainsShort: String
    val addSiteShort: String
    val backLabel: String
    val seriesOverviewTab: String
    val seasonsTab: String
    val generalCommentsTab: String
    val seasonLabel: String
    val episodeShortLabel: String
    val episodesCountFormat: String
    val seasonsCountFormat: String
    val scanSeriesComments: String
    val scanSeasonComments: String
    val scanEpisodeComments: String
    val previousEpisode: String
    val nextEpisode: String
    val minutesShort: String
    val loadingSeriesDetails: String
    val noSeasonsAvailable: String
    val noEpisodesInSeason: String
    val episodeCommentsEmpty: String
    val openSeriesPage: String
    val synopsisTitle: String
    val airingStatusLabel: String
    val clearFeedTitle: String
    val clearFeedDesc: String
    val clearFeedButton: String
    val clearFeedConfirmTitle: String
    val clearFeedConfirmBody: String
    val clearFeedConfirmAction: String
    val selectAllSources: String
    val deselectAllSources: String
    val verifyRequiredToEnable: String
    val openWebsiteCd: String
    val discoverCatalogsTitle: String
    val discoverCatalogsDesc: String
    val customizeCatalogs: String
    val editDomainTitle: String
    val editDomainHint: String
    val revealMediaButton: String
    val showAllTitles: String
    val hideAllTitles: String
    val randomFeedButton: String
    val fetchingRandomFeed: String
    val spoilerTapToReveal: String
    val translateToTurkish: String
    val translatingComment: String
    val showOriginalText: String
    val showTranslatedText: String
    val favoritesFilter: String
    val saveQuoteCd: String
    val removeQuoteCd: String
    val shareQuoteCd: String
    val feedUnseenOnly: String
    val feedShowAllHistory: String
    val weeklyDigestTitle: String
    val weeklyDigestSubtitle: String
    val weeklyDigestScanNow: String
    val weeklyDigestAiringToday: String
    val navGame: String
    val gameTitle: String
    val gameSubtitle: String
    val gameScoreLabel: String
    val gameStreakLabel: String
    val gameBestStreakLabel: String
    val gameHintButton: String
    val gameNextQuestion: String
    val gameCorrectFeedback: String
    val gameWrongFeedback: String
    val gameInspectMedia: String
    val gameLoadMoreQuestions: String
    val gameEmptyTitle: String
    val gameEmptyDesc: String
    val gameModeGuess: String
    val gameModeHigherLower: String
    val gameModeDaily5: String
    val hlTitle: String
    val hlPrompt: String
    val hlCorrectFeedback: String
    val hlWrongFeedback: String
    val hlNextDuel: String
    val dailyTitle: String
    val dailySubtitle: String
    val dailyQuestionProgress: String
    val dailyCompletedTitle: String
    val dailyCompletedDesc: String
    val dailyShareResult: String
    val moodTitle: String
    val moodSubtitle: String
    val moodLightComedy: String
    val moodPlotTwist: String
    val moodDeepDrama: String
    val moodFastAction: String
    val moodMindBending: String
    val moodTurkishClassics: String
    val moodLoading: String
    val moodTryAgain: String
    val libraryTabMedia: String
    val libraryTabSavedComments: String
    val savedCommentsEmptyTitle: String
    val savedCommentsEmptyDesc: String
    val discoverSearchHint: String
    val discoverSearchResultsTitle: String
    val discoverSearchEmpty: String
    val feedModeDiscover: String
    val feedModeForYou: String
    val feedModeHighlights: String
    val feedForYouEmptyTitle: String
    val feedForYouEmptyDesc: String
    val feedForYouScanAction: String
    val feedPulseTitle: String
    val feedPulseAiringTag: String
    val feedFocusedTitleBanner: String
    val quickAddLibraryCd: String
    val hideTitleCd: String
    val hiddenTitlesChipFormat: String
    val restoreHiddenTitles: String
    val shareAsImageOption: String
    val shareAsTextOption: String
    val compareTitle: String
    val compareSubtitle: String
    val comparePickFirst: String
    val comparePickSecond: String
    val comparePickerTitle: String
    val compareSearchPlaceholder: String
    val compareActionButton: String
    val compareLoading: String
    val compareVerdictTitle: String
    val compareBestForPrefix: String
    val compareStrengthsLabel: String
    val compareReset: String
    val compareRatingLabel: String
    val compareSentimentLabel: String
    val seasonPulseTitle: String
    val seasonPulseSubtitle: String
    val seasonPulsePeakLabel: String
    val seasonPulseDipLabel: String
    val seasonPulseAvgLabel: String
    val seriesCommentSearchHint: String
    val seriesTopicsTitle: String
    val seriesTopicsAll: String
    val libraryTabStats: String
    val statsTrackedLabel: String
    val statsSavedLabel: String
    val statsReviewsLabel: String
    val statsGameBestLabel: String
    val statsFavoriteGenresTitle: String
    val statsTopSourcesTitle: String
    val statsBadgesTitle: String
    val statsEmptyGenres: String
    val statsEmptySources: String
    val statsUnlockedLabel: String
    val statsLockedLabel: String
    val readMore: String
    val showLess: String
    val moreActionsCd: String
    val decisionAssistantTitle: String
    val decisionAssistantSubtitle: String
    val scanProgressSourcesSuffix: String
    val cfPendingCountSuffix: String
}

object TurkishStrings : AppStrings {
    override val appName = "Yorumlar"
    override val navDashboard = "Akış"
    override val navDiscover = "Keşfet"
    override val navLibrary = "Kitaplık"
    override val navTrends = "Trendler"
    override val navSettings = "Ayarlar"
    override val searchPlaceholder = "Dizi veya film adı ara (ör. Severance, Gibi)…"
    override val episodeHint = "Bölüm (ör. S02E03)"
    override val scanComments = "Yorumları Tara"
    override val customLink = "Özel Bağlantı"
    override val analyzeSentiment = "Gemini Duygu Analizi"
    override val analyzingSentiment = "Gemini analiz ediyor…"
    override val allPlatforms = "Tüm Platformlar"
    override val allSentiments = "Tüm Duygular"
    override val positive = "Olumlu"
    override val neutral = "Nötr"
    override val negative = "Olumsuz"
    override val commentsFound = "yorum"
    override val avgScore = "Duygu Puanı"
    override val aiConsensusTitle = "Yapay Zeka Bölüm Özeti"
    override val noCommentsTitle = "Henüz yorum taranmadı"
    override val noCommentsDesc = "Dizi veya film adı yazıp bölüm belirterek izleme siteleri ile Letterboxd/Trakt/IMDb topluluk yorumlarını toplayın ya da Özel Bağlantı ekleyin."
    override val searchAndScanPrompt = "Yorumları Tara"
    override val openInSource = "Kaynağa Git"
    override val groupAll = "Tümü"
    override val groupStreaming = "İzleme Siteleri"
    override val groupCommunity = "Topluluk & İnceleme"
    override val groupCustom = "Özel"
    override val discoverTitle = "Keşfet"
    override val discoverSubtitle = "Öne çıkan diziler, popüler filmler ve bugünün bölümleri"
    override val discoverFeaturedBadge = "ÖNE ÇIKANLAR"
    override val discoverAiringToday = "Bugün Yayınlanan Bölümler"
    override val discoverTrendingShows = "Popüler Diziler"
    override val discoverTopMovies = "Popüler Filmler"
    override val discoverRefresh = "Yenile"
    override val discoverFilterAll = "Tümü"
    override val discoverFilterShows = "Diziler"
    override val discoverFilterMovies = "Filmler"
    override val discoverFilterDrama = "Dram"
    override val discoverFilterSciFi = "Bilim Kurgu"
    override val discoverFilterCrime = "Suç"
    override val discoverFilterComedy = "Komedi"
    override val discoverAdded = "Kitaplıkta"
    override val discoverLoading = "Keşfet içeriği yükleniyor…"
    override val discoverEmpty = "İçerik yüklenemedi. Yenilemeyi deneyin."
    override val libraryTitle = "Medya Kitaplığı"
    override val librarySubtitle = "IMDb, TVDB, TVMaze ve Trakt meta verileriyle takip edilenler"
    override val addMedia = "Dizi / Film Ekle"
    override val searchMetadataHint = "IMDb / TVMaze / iTunes içinde ara…"
    override val metadataSourcesLabel = "Meta Veri: IMDb • TVDB • TVMaze • Trakt"
    override val trackEpisodes = "Yorumları Getir"
    override val viewComments = "Yorumlar"
    override val trackedBadge = "Takipte"
    override val settingsTitle = "Ayarlar"
    override val settingsSubtitle = "Siteler, alan adları, bildirimler ve uygulama tercihleri"
    override val settingsTabSources = "Siteler"
    override val settingsTabGeneral = "Genel"
    override val sourcesTitle = "Tarama Kaynakları"
    override val sourcesSubtitle = "İzleme siteleri ve Letterboxd/Trakt/IMDb toplulukları ayrı kategorilerde yönetilir"
    override val categoryFilter = "Kategori"
    override val protectionFilter = "Koruma"
    override val allCategories = "Tümü"
    override val allProtections = "Tümü"
    override val checkDomainsNow = "Alan Adlarını Kontrol Et"
    override val checkingDomains = "Alan adları denetleniyor…"
    override val addCustomSource = "Özel Site / Link"
    override val statusActive = "Aktif"
    override val statusCloudflare = "Cloudflare"
    override val statusRedirected = "Güncellendi"
    override val statusOffline = "Erişilemiyor"
    override val solveCloudflare = "Doğrula"
    override val clearedBadge = "Çerez Hazır"
    override val cfSolvingTitle = "Cloudflare görevi çözülüyor…"
    override val cfSolvingDesc = "Bu biraz zaman alabilir. Cloudflare görevleri bazen bir kutucuğu işaretlemek gibi elle müdahale gerektirebilir; bu nedenle işlem çok uzun sürüyorsa, işlemi tamamlamak için üst çubuktan WebView'i açın."
    override val cfManualHint = "Güvenlik kutucuğunu işaretledikten sonra çerezler otomatik kaydedilir."
    override val cfToggleWebViewCd = "WebView görünümünü aç veya kapat"
    override val cfClearedMessage = "Cloudflare doğrulaması tamamlandı, hedef yeniden taranıyor."
    override val cfCancel = "Kapat"
    override val cfOpenWebView = "WebView'i Aç"
    override val cfHideWebView = "WebView'i Gizle"
    override val trendsTitle = "Duygu Trendleri"
    override val trendsSubtitle = "Zaman içindeki yorum eğilimleri ve kaynak karşılaştırması"
    override val trendsComparisonTitle = "Kaynak Kategorisine Göre Duygu"
    override val trendsHistoryTitle = "Son Yapay Zeka Özetleri"
    override val trendsHistoryEmpty = "Henüz analiz geçmişi yok. Akış sekmesinden yorum tarayıp analiz edin."
    override val totalAnalyzed = "Analiz Edilen"
    override val positiveRatio = "Olumlu Oranı"
    override val domainHealth = "Aktif Kaynak"
    override val notificationsTitle = "Yeni Yorum Bildirimleri"
    override val notificationsDesc = "Periyodik taramada yeni yorum ve aktif alan adı değişimi bulununca bildirim gönder"
    override val checkIntervalLabel = "Alan Adı ve Yorum Kontrol Sıklığı"
    override val languageLabel = "Uygulama Dili"
    override val testNotification = "Test Bildirimi Gönder"
    override val customLinkSheetTitle = "Özel Bağlantıdan Yorum Topla"
    override val customLinkSheetDesc = "Herhangi bir dizi/film sayfasının tam bağlantısını yapıştırın. İsterseniz kalıcı kaynak olarak da kaydedebilirsiniz."
    override val customLinkUrlHint = "https://yabancidizi.news/dizi/..."
    override val customLinkTitleHint = "Dizi / Film Adı (ör. Severance)"
    override val customLinkEpisodeHint = "Bölüm Etiketi (ör. S02E03)"
    override val customLinkSaveAsSource = "Bu alan adını kalıcı kaynaklara ekle"
    override val customLinkSubmit = "Bağlantıyı Tara"
    override val cancel = "İptal"
    override val save = "Kaydet"
    override val delete = "Sil"
    override val externalIdsLabel = "Harici Kimlikler"
    override val episodesLabel = "Bölümler"
    override val selectEpisode = "Bölüm Seç"
    override val allEpisodes = "Tüm Bölümler"
    override val optionalKeysTitle = "İsteğe Bağlı API Anahtarları (Trakt / OMDb)"
    override val optionalKeysDesc = "TVMaze ve IMDb önerileri anahtar olmadan çalışır. Trakt topluluk yorumları ve OMDb puanları için anahtar girebilirsiniz."
    override val traktClientIdHint = "Trakt Client ID (isteğe bağlı)"
    override val omdbKeyHint = "OMDb API Key (isteğe bağlı)"
    override val saveKeys = "Anahtarları Kaydet"
    override val themeModeLabel = "Görünüm"
    override val themeDark = "Koyu"
    override val themeLight = "Açık"
    override val themeSystem = "Sistem"
    override val scanningStatus = "Platformlar taranıyor…"
    override val domainCheckComplete = "Alan adı taraması tamamlandı"
    override val lastCheckedPrefix = "Son kontrol:"
    override val latencyMs = "ms"
    override val spoilerBadge = "Spoiler İçerebilir"
    override val trendingMoodLabel = "Baskın Ruh Hali"
    override val aiErrorPrefix = "Gemini analiz hatası: "
    override val hours1 = "1 sa"
    override val hours6 = "6 sa"
    override val hours12 = "12 sa"
    override val hours24 = "24 sa"
    override val searchSourcesHint = "Kaynak veya alan adı ara…"
    override val filtersLabel = "Filtre"
    override val activeCountSuffix = "aktif"
    override val checkDomainsShort = "Domainleri Tara"
    override val addSiteShort = "Site Ekle"
    override val backLabel = "Geri"
    override val seriesOverviewTab = "Genel"
    override val seasonsTab = "Sezonlar"
    override val generalCommentsTab = "Genel Yorumlar"
    override val seasonLabel = "Sezon"
    override val episodeShortLabel = "Bölüm"
    override val episodesCountFormat = "bölüm"
    override val seasonsCountFormat = "sezon"
    override val scanSeriesComments = "Dizi Yorumlarını Tara"
    override val scanSeasonComments = "Sezon Yorumlarını Tara"
    override val scanEpisodeComments = "Bu Bölümü Tara"
    override val previousEpisode = "Önceki Bölüm"
    override val nextEpisode = "Sonraki Bölüm"
    override val minutesShort = "dk"
    override val loadingSeriesDetails = "Sezon ve bölüm bilgileri yükleniyor…"
    override val noSeasonsAvailable = "Bu yapım için sezon bilgisi bulunamadı."
    override val noEpisodesInSeason = "Bu sezonda henüz bölüm listelenmemiş."
    override val episodeCommentsEmpty = "Bu bölüm için henüz yorum taranmadı. Yukarıdan taramayı başlatın."
    override val openSeriesPage = "Dizi & Sezonlar"
    override val synopsisTitle = "Özet"
    override val airingStatusLabel = "Durum"
    override val clearFeedTitle = "Veri ve Akış Yönetimi"
    override val clearFeedDesc = "Akışta biriken tüm taranmış yorumları ve yapay zeka analiz özetlerini temizler."
    override val clearFeedButton = "Akışı Temizle"
    override val clearFeedConfirmTitle = "Akış Temizlensin mi?"
    override val clearFeedConfirmBody = "Taranmış tüm yorumlar ve duygu analizi geçmişi kalıcı olarak silinecek. Kitaplığınız ve kaynak ayarlarınız korunur."
    override val clearFeedConfirmAction = "Evet, Temizle"
    override val selectAllSources = "Tümünü Seç"
    override val deselectAllSources = "Tümünü Kaldır"
    override val verifyRequiredToEnable = "Etkinleştirmek için önce doğrulama yapın"
    override val openWebsiteCd = "Web sitesini tarayıcıda aç"
    override val discoverCatalogsTitle = "Keşfet Katalogları (Cinemeta & Nuvio)"
    override val discoverCatalogsDesc = "Keşfet ekranında görmek istediğiniz Cinemeta ve Nuvio kataloglarını birden çok seçin."
    override val customizeCatalogs = "Kataloglar"
    override val editDomainTitle = "Alan Adını Düzenle"
    override val editDomainHint = "Güncel alan adı (ör. ornek.com)"
    override val revealMediaButton = "Hangi Dizi / Film?"
    override val showAllTitles = "Yapımları Göster"
    override val hideAllTitles = "Yapımları Gizle"
    override val randomFeedButton = "Rastgele"
    override val fetchingRandomFeed = "Rastgele yorumlar aranıyor…"
    override val spoilerTapToReveal = "Spoiler • Görmek için dokun"
    override val translateToTurkish = "Türkçeye Çevir"
    override val translatingComment = "Çevriliyor…"
    override val showOriginalText = "Orijinali Göster"
    override val showTranslatedText = "Çeviriyi Göster"
    override val favoritesFilter = "Favoriler"
    override val saveQuoteCd = "Alıntıyı kaydet"
    override val removeQuoteCd = "Favorilerden çıkar"
    override val shareQuoteCd = "Yorumu paylaş"
    override val feedUnseenOnly = "Yeni Akış"
    override val feedShowAllHistory = "Geçmişi Göster"
    override val weeklyDigestTitle = "Haftalık İzleme Özeti"
    override val weeklyDigestSubtitle = "Kitaplığındaki yapımlar için son izleyici nabzı ve bugünün bölümleri"
    override val weeklyDigestScanNow = "Özeti Güncelle"
    override val weeklyDigestAiringToday = "Bugün Yeni Bölüm"
    override val navGame = "Oyun"
    override val gameTitle = "Sinema Oyunları"
    override val gameSubtitle = "Gerçek izleyici yorumlarıyla bilgini test et"
    override val gameScoreLabel = "Doğru"
    override val gameStreakLabel = "Seri"
    override val gameBestStreakLabel = "Rekor"
    override val gameHintButton = "İpucu"
    override val gameNextQuestion = "Sonraki Soru"
    override val gameCorrectFeedback = "Doğru bildin!"
    override val gameWrongFeedback = "Yanlış tahmin — Doğru cevap:"
    override val gameInspectMedia = "Yapımı İncele"
    override val gameLoadMoreQuestions = "Yeni Sorular Getir"
    override val gameEmptyTitle = "Oyun için yorum toplanıyor"
    override val gameEmptyDesc = "Gerçek yorumlardan soru üretmek için aşağıdaki tuşa dokun."
    override val gameModeGuess = "Hangi Yapım?"
    override val gameModeHigherLower = "Yüksek / Düşük"
    override val gameModeDaily5 = "Günlük 5'li"
    override val hlTitle = "Puanı Tahmin Et"
    override val hlPrompt = "Hangisinin IMDb puanı daha yüksek?"
    override val hlCorrectFeedback = "Harika! Daha yüksek puanlı yapımı seçtin."
    override val hlWrongFeedback = "Kaçtı! Diğer yapımın IMDb puanı daha yüksekti."
    override val hlNextDuel = "Sonraki Düello"
    override val dailyTitle = "Günlük 5'li Meydan Okuma"
    override val dailySubtitle = "Bugünün 5 özel yorumunu bil, sonucunu tek tuşla paylaş"
    override val dailyQuestionProgress = "Soru"
    override val dailyCompletedTitle = "Bugünkü Meydan Okuma Tamamlandı!"
    override val dailyCompletedDesc = "Skorunu arkadaşlarınla paylaşabilir, yarın yeni 5 soruyla geri dönebilirsin."
    override val dailyShareResult = "Sonucu Paylaş"
    override val moodTitle = "Ne İzlesem?"
    override val moodSubtitle = "Ruh halini seç, izleyici yorumlarına göre 3 yapım önerelim"
    override val moodLightComedy = "Kafamı Dağıt"
    override val moodPlotTwist = "Sonunda Şok Etsin"
    override val moodDeepDrama = "Derin & Duygusal"
    override val moodFastAction = "Tempolu Aksiyon"
    override val moodMindBending = "Beyin Yakan"
    override val moodTurkishClassics = "Yerli Efsaneler"
    override val moodLoading = "Yorumlardan öneriler hazırlanıyor…"
    override val moodTryAgain = "Yeni Öneriler Getir"
    override val libraryTabMedia = "Dizi & Filmler"
    override val libraryTabSavedComments = "Kayıtlı Yorumlar"
    override val savedCommentsEmptyTitle = "Henüz kayıtlı yorum yok"
    override val savedCommentsEmptyDesc = "Beğendiğin yorumların sağ altındaki yer imi simgesine dokunarak burada saklayabilirsin."
    override val discoverSearchHint = "Dizi veya film ara (IMDb, TVMaze, Katalog)…"
    override val discoverSearchResultsTitle = "Arama Sonuçları"
    override val discoverSearchEmpty = "Eşleşen yapım bulunamadı. Farklı bir isimle aramayı dene."
    override val feedModeDiscover = "Rastgele Keşif"
    override val feedModeForYou = "Sana Özel"
    override val feedModeHighlights = "Öne Çıkanlar"
    override val feedForYouEmptyTitle = "Kitaplığından henüz yorum yok"
    override val feedForYouEmptyDesc = "Kitaplığındaki dizi ve filmlerden taze izleyici yorumları toplamak için aşağı dokun."
    override val feedForYouScanAction = "Kitaplığımdan Yorum Çek"
    override val feedPulseTitle = "Günün Nabzı"
    override val feedPulseAiringTag = "Bugün"
    override val feedFocusedTitleBanner = "Odaklanılan Yapım"
    override val quickAddLibraryCd = "Kitaplığa ekle"
    override val hideTitleCd = "Bu yapımı gizle"
    override val hiddenTitlesChipFormat = "gizli yapım"
    override val restoreHiddenTitles = "Geri Al"
    override val shareAsImageOption = "Alıntı Görseli Paylaş (PNG)"
    override val shareAsTextOption = "Metin Olarak Paylaş"
    override val compareTitle = "Hangisini İzlesem?"
    override val compareSubtitle = "İki dizi veya filmi IMDb puanı ve izleyici yorumlarıyla kıyasla"
    override val comparePickFirst = "1. Yapımı Seç"
    override val comparePickSecond = "2. Yapımı Seç"
    override val comparePickerTitle = "Yapım Seç"
    override val compareSearchPlaceholder = "Listede ara…"
    override val compareActionButton = "Yorumlarla Kıyasla"
    override val compareLoading = "İki yapım izleyici yorumlarıyla kıyaslanıyor…"
    override val compareVerdictTitle = "Yapay Zeka Kararı"
    override val compareBestForPrefix = "Kime Göre:"
    override val compareStrengthsLabel = "Öne Çıkanlar"
    override val compareReset = "Temizle"
    override val compareRatingLabel = "IMDb"
    override val compareSentimentLabel = "Olumlu"
    override val seasonPulseTitle = "Sezon Nabzı"
    override val seasonPulseSubtitle = "Bölüm puanları ve izleyici tepkilerine göre tempo eğrisi"
    override val seasonPulsePeakLabel = "Zirve"
    override val seasonPulseDipLabel = "Durgun"
    override val seasonPulseAvgLabel = "Ort."
    override val seriesCommentSearchHint = "Bu yapımın yorumlarında ara…"
    override val seriesTopicsTitle = "Öne Çıkan Konular"
    override val seriesTopicsAll = "Tümü"
    override val libraryTabStats = "Profil"
    override val statsTrackedLabel = "Kitaplık"
    override val statsSavedLabel = "Kayıtlı"
    override val statsReviewsLabel = "Yorum"
    override val statsGameBestLabel = "Oyun Rekoru"
    override val statsFavoriteGenresTitle = "En Çok Takip Ettiğin Türler"
    override val statsTopSourcesTitle = "En Çok Okuduğun Kaynaklar"
    override val statsBadgesTitle = "Sinema Rozetleri"
    override val statsEmptyGenres = "Tür dağılımını görmek için kitaplığına birkaç yapım ekle."
    override val statsEmptySources = "Kaynak istatistiği için birkaç yorum tara."
    override val statsUnlockedLabel = "Kazanıldı"
    override val statsLockedLabel = "Kilitli"
    override val readMore = "Devamını oku"
    override val showLess = "Daha az göster"
    override val moreActionsCd = "Diğer işlemler"
    override val decisionAssistantTitle = "Karar Asistanı"
    override val decisionAssistantSubtitle = "Ruh haline göre öneri al veya iki yapımı kıyasla"
    override val scanProgressSourcesSuffix = "kaynak tarandı"
    override val cfPendingCountSuffix = "site doğrulama bekliyor"
}

object EnglishStrings : AppStrings {
    override val appName = "Yorumlar"
    override val navDashboard = "Feed"
    override val navDiscover = "Discover"
    override val navLibrary = "Library"
    override val navTrends = "Trends"
    override val navSettings = "Settings"
    override val searchPlaceholder = "Search TV show or movie (e.g. Severance, Gibi)…"
    override val episodeHint = "Episode (e.g. S02E03)"
    override val scanComments = "Scan Comments"
    override val customLink = "Custom Link"
    override val analyzeSentiment = "Gemini Sentiment"
    override val analyzingSentiment = "Gemini analyzing…"
    override val allPlatforms = "All Platforms"
    override val allSentiments = "All Sentiments"
    override val positive = "Positive"
    override val neutral = "Neutral"
    override val negative = "Negative"
    override val commentsFound = "comments"
    override val avgScore = "Sentiment"
    override val aiConsensusTitle = "AI Episode Consensus"
    override val noCommentsTitle = "No comments scanned yet"
    override val noCommentsDesc = "Enter a show or movie name and optional episode to aggregate reviews across streaming sites and Letterboxd/Trakt/IMDb communities, or paste a Custom Link."
    override val searchAndScanPrompt = "Scan Comments"
    override val openInSource = "Open Source"
    override val groupAll = "All"
    override val groupStreaming = "Streaming Sites"
    override val groupCommunity = "Community & Reviews"
    override val groupCustom = "Custom"
    override val discoverTitle = "Discover"
    override val discoverSubtitle = "Featured shows, popular movies, and episodes airing today"
    override val discoverFeaturedBadge = "FEATURED"
    override val discoverAiringToday = "Airing Today"
    override val discoverTrendingShows = "Popular TV Shows"
    override val discoverTopMovies = "Popular Movies"
    override val discoverRefresh = "Refresh"
    override val discoverFilterAll = "All"
    override val discoverFilterShows = "TV Shows"
    override val discoverFilterMovies = "Movies"
    override val discoverFilterDrama = "Drama"
    override val discoverFilterSciFi = "Sci-Fi"
    override val discoverFilterCrime = "Crime"
    override val discoverFilterComedy = "Comedy"
    override val discoverAdded = "In Library"
    override val discoverLoading = "Loading Discover catalog…"
    override val discoverEmpty = "Could not load catalog. Try refreshing."
    override val libraryTitle = "Media Library"
    override val librarySubtitle = "Tracked titles enriched with IMDb, TVDB, TVMaze & Trakt metadata"
    override val addMedia = "Add Show / Movie"
    override val searchMetadataHint = "Search IMDb / TVMaze / iTunes…"
    override val metadataSourcesLabel = "Metadata: IMDb • TVDB • TVMaze • Trakt"
    override val trackEpisodes = "Fetch Comments"
    override val viewComments = "Comments"
    override val trackedBadge = "Tracked"
    override val settingsTitle = "Settings"
    override val settingsSubtitle = "Sites, active domains, notifications, and app preferences"
    override val settingsTabSources = "Sites"
    override val settingsTabGeneral = "General"
    override val sourcesTitle = "Scraping Sources"
    override val sourcesSubtitle = "Streaming sites and Letterboxd/Trakt/IMDb communities are organized in separate groups"
    override val categoryFilter = "Category"
    override val protectionFilter = "Protection"
    override val allCategories = "All"
    override val allProtections = "All"
    override val checkDomainsNow = "Check Active Domains"
    override val checkingDomains = "Checking domains…"
    override val addCustomSource = "Custom Link / Site"
    override val statusActive = "Active"
    override val statusCloudflare = "Cloudflare"
    override val statusRedirected = "Updated"
    override val statusOffline = "Unreachable"
    override val solveCloudflare = "Verify"
    override val clearedBadge = "Cookie Ready"
    override val cfSolvingTitle = "Solving Cloudflare challenge…"
    override val cfSolvingDesc = "This may take a moment. Cloudflare challenges sometimes require manual interaction such as checking a box; if this takes too long, open the WebView from the top bar to finish it."
    override val cfManualHint = "Once you check the verification box, cookies are saved automatically."
    override val cfToggleWebViewCd = "Toggle WebView visibility"
    override val cfClearedMessage = "Cloudflare verification complete, rescanning target."
    override val cfCancel = "Close"
    override val cfOpenWebView = "Open WebView"
    override val cfHideWebView = "Hide WebView"
    override val trendsTitle = "Sentiment Trends"
    override val trendsSubtitle = "Comment sentiment trajectories over time & category breakdown"
    override val trendsComparisonTitle = "Sentiment by Source Category"
    override val trendsHistoryTitle = "Recent AI Consensus Summaries"
    override val trendsHistoryEmpty = "No analysis history yet. Scan and analyze comments from Feed."
    override val totalAnalyzed = "Analyzed"
    override val positiveRatio = "Positive Rate"
    override val domainHealth = "Active Sources"
    override val notificationsTitle = "New Comment Push Alerts"
    override val notificationsDesc = "Send notifications when periodic checks detect new comments or domain updates"
    override val checkIntervalLabel = "Domain & Comment Check Interval"
    override val languageLabel = "App Language"
    override val testNotification = "Send Test Alert"
    override val customLinkSheetTitle = "Scrape Custom Link"
    override val customLinkSheetDesc = "Paste any TV show, movie, or episode page URL to parse its comments directly. Optionally save its domain as a source."
    override val customLinkUrlHint = "https://yabancidizi.news/dizi/..."
    override val customLinkTitleHint = "Show / Movie Title (e.g. Severance)"
    override val customLinkEpisodeHint = "Episode Label (e.g. S02E03)"
    override val customLinkSaveAsSource = "Save this domain as a persistent source"
    override val customLinkSubmit = "Scan Link"
    override val cancel = "Cancel"
    override val save = "Save"
    override val delete = "Delete"
    override val externalIdsLabel = "External IDs"
    override val episodesLabel = "Episodes"
    override val selectEpisode = "Select Episode"
    override val allEpisodes = "All Episodes"
    override val optionalKeysTitle = "Optional API Keys (Trakt / OMDb)"
    override val optionalKeysDesc = "TVMaze and IMDb suggestions work without keys. Enter optional keys for Trakt community comments & OMDb ratings."
    override val traktClientIdHint = "Trakt Client ID (optional)"
    override val omdbKeyHint = "OMDb API Key (optional)"
    override val saveKeys = "Save Keys"
    override val themeModeLabel = "Appearance"
    override val themeDark = "Dark"
    override val themeLight = "Light"
    override val themeSystem = "System"
    override val scanningStatus = "Scanning platforms…"
    override val domainCheckComplete = "Domain health check complete"
    override val lastCheckedPrefix = "Last checked:"
    override val latencyMs = "ms"
    override val spoilerBadge = "Possible Spoiler"
    override val trendingMoodLabel = "Dominant Mood"
    override val aiErrorPrefix = "Gemini analysis error: "
    override val hours1 = "1h"
    override val hours6 = "6h"
    override val hours12 = "12h"
    override val hours24 = "24h"
    override val searchSourcesHint = "Search sources or domains…"
    override val filtersLabel = "Filter"
    override val activeCountSuffix = "enabled"
    override val checkDomainsShort = "Check Domains"
    override val addSiteShort = "Add Site"
    override val backLabel = "Back"
    override val seriesOverviewTab = "Overview"
    override val seasonsTab = "Seasons"
    override val generalCommentsTab = "Series Comments"
    override val seasonLabel = "Season"
    override val episodeShortLabel = "Episode"
    override val episodesCountFormat = "episodes"
    override val seasonsCountFormat = "seasons"
    override val scanSeriesComments = "Scan Series Comments"
    override val scanSeasonComments = "Scan Season Comments"
    override val scanEpisodeComments = "Scan This Episode"
    override val previousEpisode = "Previous Ep"
    override val nextEpisode = "Next Ep"
    override val minutesShort = "min"
    override val loadingSeriesDetails = "Loading seasons and episodes…"
    override val noSeasonsAvailable = "No season details available for this title."
    override val noEpisodesInSeason = "No episodes listed for this season yet."
    override val episodeCommentsEmpty = "No comments scanned for this episode yet. Tap Scan above to fetch reviews."
    override val openSeriesPage = "Series & Seasons"
    override val synopsisTitle = "Overview"
    override val airingStatusLabel = "Status"
    override val clearFeedTitle = "Feed & Data Management"
    override val clearFeedDesc = "Removes all scanned comments and AI sentiment summaries from the feed."
    override val clearFeedButton = "Clear Feed"
    override val clearFeedConfirmTitle = "Clear Feed?"
    override val clearFeedConfirmBody = "All scanned comments and sentiment analysis history will be deleted. Your Library and source settings will remain untouched."
    override val clearFeedConfirmAction = "Yes, Clear"
    override val selectAllSources = "Select All"
    override val deselectAllSources = "Deselect All"
    override val verifyRequiredToEnable = "Verify first to enable this source"
    override val openWebsiteCd = "Open website in browser"
    override val discoverCatalogsTitle = "Discover Catalogs (Cinemeta & Nuvio)"
    override val discoverCatalogsDesc = "Multi-select which Cinemeta and Nuvio catalogs appear on your Discover screen."
    override val customizeCatalogs = "Catalogs"
    override val editDomainTitle = "Edit Domain"
    override val editDomainHint = "Current domain (e.g. example.com)"
    override val revealMediaButton = "Which Show / Movie?"
    override val showAllTitles = "Show Titles"
    override val hideAllTitles = "Hide Titles"
    override val randomFeedButton = "Random"
    override val fetchingRandomFeed = "Finding random reviews…"
    override val spoilerTapToReveal = "Spoiler • Tap to reveal"
    override val translateToTurkish = "Translate to TR"
    override val translatingComment = "Translating…"
    override val showOriginalText = "Show Original"
    override val showTranslatedText = "Show Translation"
    override val favoritesFilter = "Favorites"
    override val saveQuoteCd = "Save quote"
    override val removeQuoteCd = "Remove from favorites"
    override val shareQuoteCd = "Share review"
    override val feedUnseenOnly = "Fresh Feed"
    override val feedShowAllHistory = "All History"
    override val weeklyDigestTitle = "Weekly Watch Digest"
    override val weeklyDigestSubtitle = "Latest viewer pulse and airing episodes for your tracked library"
    override val weeklyDigestScanNow = "Refresh Digest"
    override val weeklyDigestAiringToday = "Airing Today"
    override val navGame = "Game"
    override val gameTitle = "Cinema Games"
    override val gameSubtitle = "Test your instincts with real viewer reviews"
    override val gameScoreLabel = "Correct"
    override val gameStreakLabel = "Streak"
    override val gameBestStreakLabel = "Best"
    override val gameHintButton = "Hint"
    override val gameNextQuestion = "Next Question"
    override val gameCorrectFeedback = "Spot on!"
    override val gameWrongFeedback = "Not quite — Answer:"
    override val gameInspectMedia = "Open Title"
    override val gameLoadMoreQuestions = "Fetch More Questions"
    override val gameEmptyTitle = "Gathering reviews for the game"
    override val gameEmptyDesc = "Tap below to pull fresh viewer reviews and start playing."
    override val gameModeGuess = "Guess Title"
    override val gameModeHigherLower = "Higher / Lower"
    override val gameModeDaily5 = "Daily 5"
    override val hlTitle = "Higher or Lower"
    override val hlPrompt = "Which title has the higher IMDb rating?"
    override val hlCorrectFeedback = "Nice! That title has the higher rating."
    override val hlWrongFeedback = "Close! The other title scored higher on IMDb."
    override val hlNextDuel = "Next Duel"
    override val dailyTitle = "Daily 5 Cinema Challenge"
    override val dailySubtitle = "Guess today's 5 curated reviews and share your spoiler-free score"
    override val dailyQuestionProgress = "Question"
    override val dailyCompletedTitle = "Today's Challenge Complete!"
    override val dailyCompletedDesc = "Share your score grid or come back tomorrow for 5 fresh reviews."
    override val dailyShareResult = "Share Score"
    override val moodTitle = "What Should I Watch?"
    override val moodSubtitle = "Pick a mood for 3 picks grounded in real viewer reviews"
    override val moodLightComedy = "Feel-Good"
    override val moodPlotTwist = "Shocking Twist"
    override val moodDeepDrama = "Deep & Emotional"
    override val moodFastAction = "Fast Action"
    override val moodMindBending = "Mind-Bending"
    override val moodTurkishClassics = "Turkish Classics"
    override val moodLoading = "Curating picks from reviews…"
    override val moodTryAgain = "Refresh Picks"
    override val libraryTabMedia = "Shows & Movies"
    override val libraryTabSavedComments = "Saved Reviews"
    override val savedCommentsEmptyTitle = "No saved reviews yet"
    override val savedCommentsEmptyDesc = "Tap the bookmark icon on any review to keep your favorite quotes right here."
    override val discoverSearchHint = "Search shows or movies (IMDb, TVMaze, Catalog)…"
    override val discoverSearchResultsTitle = "Search Results"
    override val discoverSearchEmpty = "No matching titles found. Try a different name."
    override val feedModeDiscover = "Discovery"
    override val feedModeForYou = "For You"
    override val feedModeHighlights = "Highlights"
    override val feedForYouEmptyTitle = "No reviews for your Library yet"
    override val feedForYouEmptyDesc = "Tap below to fetch fresh viewer reviews for the shows and movies in your Library."
    override val feedForYouScanAction = "Fetch From My Library"
    override val feedPulseTitle = "Today's Pulse"
    override val feedPulseAiringTag = "Today"
    override val feedFocusedTitleBanner = "Focused Title"
    override val quickAddLibraryCd = "Add to Library"
    override val hideTitleCd = "Hide this title"
    override val hiddenTitlesChipFormat = "hidden titles"
    override val restoreHiddenTitles = "Restore"
    override val shareAsImageOption = "Share Quote Image (PNG)"
    override val shareAsTextOption = "Share as Text"
    override val compareTitle = "Which Should I Watch?"
    override val compareSubtitle = "Compare two shows or movies with IMDb scores and viewer reviews"
    override val comparePickFirst = "Pick Title 1"
    override val comparePickSecond = "Pick Title 2"
    override val comparePickerTitle = "Select Title"
    override val compareSearchPlaceholder = "Filter titles…"
    override val compareActionButton = "Compare With Reviews"
    override val compareLoading = "Comparing both titles from viewer reviews…"
    override val compareVerdictTitle = "AI Verdict"
    override val compareBestForPrefix = "Best For:"
    override val compareStrengthsLabel = "Highlights"
    override val compareReset = "Reset"
    override val compareRatingLabel = "IMDb"
    override val compareSentimentLabel = "Positive"
    override val seasonPulseTitle = "Season Pulse"
    override val seasonPulseSubtitle = "Episode-by-episode rating and viewer sentiment curve"
    override val seasonPulsePeakLabel = "Peak"
    override val seasonPulseDipLabel = "Dip"
    override val seasonPulseAvgLabel = "Avg"
    override val seriesCommentSearchHint = "Search within this title's reviews…"
    override val seriesTopicsTitle = "Hot Topics"
    override val seriesTopicsAll = "All"
    override val libraryTabStats = "Profile"
    override val statsTrackedLabel = "Tracked"
    override val statsSavedLabel = "Saved"
    override val statsReviewsLabel = "Reviews"
    override val statsGameBestLabel = "Best Streak"
    override val statsFavoriteGenresTitle = "Your Top Genres"
    override val statsTopSourcesTitle = "Most Read Sources"
    override val statsBadgesTitle = "Cinema Badges"
    override val statsEmptyGenres = "Add a few shows or movies to your Library to see your genre profile."
    override val statsEmptySources = "Scan some reviews to see your top reading sources."
    override val statsUnlockedLabel = "Unlocked"
    override val statsLockedLabel = "Locked"
    override val readMore = "Read more"
    override val showLess = "Show less"
    override val moreActionsCd = "More actions"
    override val decisionAssistantTitle = "Watch Assistant"
    override val decisionAssistantSubtitle = "Get mood picks or compare two titles side-by-side"
    override val scanProgressSourcesSuffix = "sources scanned"
    override val cfPendingCountSuffix = "sites need verification"
}

fun stringsFor(language: AppLanguage): AppStrings = when (language) {
    AppLanguage.TR -> TurkishStrings
    AppLanguage.EN -> EnglishStrings
}

val LocalAppStrings = staticCompositionLocalOf<AppStrings> { TurkishStrings }
