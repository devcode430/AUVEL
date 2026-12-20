package com.music.bitchord

import android.app.Application
import androidx.annotation.OptIn
import androidx.compose.ui.ComposeUiFlags
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.media3.common.util.UnstableApi
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okhttp3.OkHttpClient
import com.music.bitchord.auth.AuthStore
import com.music.bitchord.data.DebugLog
import com.music.bitchord.data.Http
import com.music.bitchord.data.YouTubeThumbnailFallback
import com.music.bitchord.data.lyrics.LyricsTranslation
import androidx.appcompat.app.AppCompatDelegate
import com.music.bitchord.ui.player.AndroidPlayerHost
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.bitchord.data.canvas.CanvasCache
import com.music.bitchord.data.smb.SmbCoverFetcher
import com.music.bitchord.data.webdav.WebDavCoilAuth
import com.music.bitchord.data.canvas.SpotifyToken
import com.music.bitchord.data.spotify.SpotifyLibrary
import com.music.bitchord.playback.AudioCache
import com.music.bitchord.playback.LastPlayed
import com.music.bitchord.playback.BoundedContextPersistence
import com.music.bitchord.playback.OriginalVersion
import com.music.bitchord.data.innertube.Innertube
import com.music.bitchord.data.innertube.AndroidStreamHooks
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.scrobbling.LastFM
import com.music.bitchord.data.scrobbling.ScrobbleRetry
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.SearchHistory
import com.music.bitchord.data.sources.SourceRegistry
import com.music.bitchord.data.stats.ArtistFacts
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.download.Downloads
import com.music.bitchord.download.PlaylistSync
import androidx.work.Configuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.concurrent.thread

class BitChordApplication : Application(), SingletonImageLoader.Factory, Configuration.Provider {

    init {

        if (!BuildConfig.DEBUG) System.setProperty("slf4j.internal.verbosity", "ERROR")
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    @OptIn(UnstableApi::class)
    @kotlin.OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate() {
        super.onCreate()

        com.music.bitchord.data.auvel.AuvelLog.init(this)

        AndroidStreamHooks.installEarly()
        PlayerPlatform.install(AndroidPlayerHost(this))
        com.music.bitchord.ui.screens.SpeedDialSetting.enabled = AppSettings.homeSpeedDial
        com.music.bitchord.ui.AppUi.install(com.music.bitchord.ui.AndroidAppUiHost)

        if (BuildConfig.DEBUG) {
            DebugLog.sink = DebugLog.Sink { level, tag, message, error ->
                when (level) {
                    'D' -> android.util.Log.d(tag, message, error)
                    'I' -> android.util.Log.i(tag, message, error)
                    'W' -> android.util.Log.w(tag, message, error)
                    else -> android.util.Log.e(tag, message, error)
                }
            }
        } else {

            androidx.media3.common.util.Log.setLogLevel(androidx.media3.common.util.Log.LOG_LEVEL_OFF)

            java.util.logging.LogManager.getLogManager().reset()
            java.util.logging.Logger.getLogger("").level = java.util.logging.Level.OFF
        }

        ComposeUiFlags.isAdaptiveRefreshRateEnabled = false

        SpotifyLibrary.auth = SpotifyLibrary.Auth {
            SpotifyToken.accessToken()?.let { SpotifyLibrary.Tokens(it, SpotifyToken.clientToken()) }
        }

        Innertube.appLanguage = { AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag() }
        migrateScriptOnlyAppLocale()
        LyricsTranslation.cacheDir = cacheDir

        authStore = AuthStore(this)

        val backgroundInit = thread(name = "startup-init") {

            safeInit("SourceRegistry") { SourceRegistry.init(this) }
            safeInit("InnerTubeX") { AndroidStreamHooks.initInnerTubeX(this) }

            safeInit("CanvasCache") { CanvasCache.init(this) }
        }

        val restoredSession = authStore.activeSession
        if (restoredSession != null && authStore.activeAccountId == null) {
            authStore.select(restoredSession.accountId, restoredSession.activeProfileId)
        }
        authStore.cookie = restoredSession?.cookie
        Innertube.cookie = restoredSession?.cookie

        if (restoredSession != null) {

            restoredSession.profiles.firstOrNull { it.profileId == restoredSession.activeProfileId }
                ?.let { Innertube.selectChannel(it.pageId, it.dataSyncId, it.authUser) }
            CoroutineScope(Dispatchers.IO).launch { Innertube.ensureSessionScope() }
        }
        AppSettings.init(this, authStore)

        ScrobbleRetry.install(this)

        com.music.bitchord.data.sources.addon.AddonAuth.init(this)

        com.music.bitchord.playback.audio.LosslessOutput.init(this)

        SearchHistory.init(this)
        LastPlayed.init(this)
        BoundedContextPersistence.init(this)
        com.music.bitchord.playback.PartyPersonalQueueStash.init(this)

        OriginalVersion.init(this)

        val recordInit = thread(name = "startup-records") {
            safeInit("Downloads") { Downloads.init(this) }
        }

        ListeningStats.init(this)

        AudioCache.init(this)

        val versionUpdated = AppSettings.consumeVersionUpdate(BuildConfig.VERSION_CODE)

        backgroundInit.join()
        recordInit.join()
        safeInit("PlaylistSync") { PlaylistSync.init(this) }
        safeInit("DriveBackup") { com.music.bitchord.data.backup.DriveBackup.init(this) }
        safeInit("LastFM") { initLastfm() }
        safeInit("Presence") { com.music.bitchord.data.presence.AndroidPresence.install(this) }
        safeInit("LanConnect") { com.music.bitchord.connect.LanConnect.init(this) }
        safeInit("KaraokeDevice") { com.music.bitchord.playback.karaoke.KaraokeDevice.install(this) }
        safeInit("AutomixModels") { com.music.bitchord.playback.smart.AutomixModels.install(this) }
        safeInit("ListenTogether") { ListenTogether.init(this) }
        safeInit("ArtistFacts") { ArtistFacts.init(this) }
        safeInit("SpotifyToken") { SpotifyToken.init(this) }
        if (versionUpdated) {
            safeInit("ImageCacheClear") {
                SingletonImageLoader.get(this).let { loader ->
                    loader.memoryCache?.clear()
                    loader.diskCache?.clear()
                }
            }
        }
        CoroutineScope(Dispatchers.IO).launch {
            safeInitSuspend("OrphanReclaim") {
                Downloads.reclaimOrphanedPackages(this@BitChordApplication)
                Downloads.reclaimOrphanedArtwork(this@BitChordApplication)
            }
        }
        safeInit("ScrobbleFlush") { ScrobbleRetry.flushAsync() }
        com.music.bitchord.data.auvel.AuvelLog.event(
            "startup", "all init done at " +
                "${com.music.bitchord.data.auvel.AuvelLog.uptimeMs()}ms",
        )
    }

    private fun safeInit(name: String, block: () -> Unit) {
        runCatching(block).onFailure { e ->
            com.music.bitchord.data.auvel.AuvelLog.event(
                "startup-init-failed",
                "$name: ${e.javaClass.simpleName}: ${e.message}",
            )
            com.music.bitchord.data.auvel.AuvelLog.count("startup.init_failed")
        }
    }

    private suspend fun safeInitSuspend(name: String, block: suspend () -> Unit) {
        runCatching { block() }.onFailure { e ->
            com.music.bitchord.data.auvel.AuvelLog.event(
                "startup-init-failed",
                "$name: ${e.javaClass.simpleName}: ${e.message}",
            )
            com.music.bitchord.data.auvel.AuvelLog.count("startup.init_failed")
        }
    }

    private val coilHttpClient: OkHttpClient by lazy {

        Http.transportClient.newBuilder()
            .dispatcher(okhttp3.Dispatcher())
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header(
                            "User-Agent",
                            "BitChord/${BuildConfig.VERSION_NAME} (Android; +https://github.com/kushagrasinghx/BitChord)",
                        )
                        .build(),
                )
            }
            .build()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)

            .components {
                add(WebDavCoilAuth())

                add(YouTubeThumbnailFallback())

                add(SmbCoverFetcher.Factory())

                add(SvgDecoder.Factory())

                add(OkHttpNetworkFetcherFactory(callFactory = { coilHttpClient }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(100L * 1024 * 1024)
                    .build()
            }

            .crossfade(200)
            .allowHardware(!emulatedGpu)
            .build()

    private val emulatedGpu: Boolean by lazy {
        listOf("/vendor/lib64", "/vendor/lib", "/system/lib64", "/system/lib")
            .any { java.io.File("$it/egl/libEGL_emulation.so").exists() }
    }

    private fun initLastfm() {
        val sessionKey = AppSettings.lastfmSessionKey.value
        if (sessionKey.isBlank()) return
        val endpoint = AppSettings.lastfmEndpoint.value.ifBlank { LastFM.DEFAULT_API_ENDPOINT }
        val apiKey = AppSettings.lastfmApiKey.value.trim()
        val secret = AppSettings.lastfmSecret.value.trim()
        if (apiKey.isBlank() || secret.isBlank()) return
        LastFM.configure(
            endpoint = endpoint,
            apiKey = apiKey,
            secret = secret,
            sessionKey = sessionKey,
        )
    }

    companion object {
        lateinit var authStore: AuthStore
            private set

        private fun migrateScriptOnlyAppLocale() {
            val current = AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag()
            val replacement = when (current) {
                "zh-Hant" -> "zh-TW"
                "zh-Hans" -> "zh-CN"
                else -> return
            }
            AppCompatDelegate.setApplicationLocales(
                androidx.core.os.LocaleListCompat.forLanguageTags(replacement),
            )
        }
    }
}
