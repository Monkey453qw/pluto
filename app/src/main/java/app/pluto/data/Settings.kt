package app.pluto.data

import android.content.Context
import androidx.core.content.edit
import app.pluto.core.extras.SponsorBlock
import app.pluto.core.stream.StreamProtocol
import app.pluto.core.stream.StreamQuality
import app.pluto.util.AppJson
import app.pluto.util.CrashLog
import app.pluto.util.Schema
import app.pluto.util.VideoCaps
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** A picture height to aim for; [AUTO] follows the screen and the network (see [Settings.videoHeight]). */
@Serializable
enum class VideoQuality(val height: Int?, val label: String) {
    @SerialName("AUTO") AUTO(null, "Auto"),
    @SerialName("P144") P144(144, "144p"), @SerialName("P240") P240(240, "240p"), @SerialName("P360") P360(360, "360p"),
    @SerialName("P480") P480(480, "480p"), @SerialName("P720") P720(720, "720p"), @SerialName("P1080") P1080(1080, "1080p"),
    @SerialName("P1440") P1440(1440, "1440p"), @SerialName("P2160") P2160(2160, "2160p (4K)"),
}

@Serializable
enum class AudioQuality(val label: String, val detail: String, val stream: StreamQuality) {
    @SerialName("LOW") LOW("Low", "≈50 kbps · saves data", StreamQuality.LOW),
    @SerialName("NORMAL") NORMAL("Normal", "≈128 kbps", StreamQuality.AUTO),
    @SerialName("HIGH") HIGH("High", "Best available · ≈130–160 kbps, 256 kbps with Premium", StreamQuality.HIGH),
}

/** How video bytes travel; see [StreamProtocol]. */
@Serializable
enum class Transport(val label: String, val detail: String, val protocol: StreamProtocol) {
    @SerialName("AUTO") AUTO("Automatic", "Classic URLs, or SABR when a video has none", StreamProtocol.AUTO),
    @SerialName("CLASSIC") CLASSIC("Classic", "Range requests to a googlevideo URL", StreamProtocol.CLASSIC),
    @SerialName("SABR") SABR("SABR", "YouTube's newer server-driven streaming", StreamProtocol.SABR),
}

/** How many videos a feed shows at once; pinching it moves between them. */
@Serializable
enum class FeedLayout(val label: String) { @SerialName("LARGE") LARGE("Large"), @SerialName("MIXED") MIXED("Mixed"), @SerialName("COMPACT") COMPACT("Compact") }

/** Home's arrangement: Pluto's mix of wide and paired cards, or YouTube's one large card per row. */
@Serializable
enum class HomeLayout(val label: String) { @SerialName("PLUTO") PLUTO("Pluto"), @SerialName("YOUTUBE") YOUTUBE("YouTube") }

/** A button that can sit on the video controls, in portrait and in fullscreen. */
@Serializable
enum class PlayerButton(val label: String) {
    @SerialName("SPEED") SPEED("Speed"),
    @SerialName("QUALITY") QUALITY("Quality"),
    @SerialName("CAPTIONS") CAPTIONS("Captions"),
    @SerialName("LOOP") LOOP("Loop"),
    @SerialName("PIP") PIP("Picture in picture"),
    @SerialName("AUDIO_ONLY") AUDIO_ONLY("Audio only"),
    @SerialName("LOCK") LOCK("Lock screen"),
    @SerialName("CHAPTERS") CHAPTERS("Chapters & Ask"),
    @SerialName("COPY_LINK") COPY_LINK("Copy link at time"),
    @SerialName("SETTINGS") SETTINGS("Settings"),
}

/** Speeds offered by the player dial and the default speed setting, up to 4x. */
val PLAYBACK_SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f, 3.5f, 4f)

/** Top rows. The bottom row defaults to playback speed and quality, so those leave the top. */
val DEFAULT_PLAYER_BUTTONS_PORTRAIT = listOf(PlayerButton.PIP, PlayerButton.CAPTIONS, PlayerButton.SETTINGS)
val DEFAULT_PLAYER_BUTTONS_PORTRAIT_BOTTOM = listOf(PlayerButton.SPEED, PlayerButton.QUALITY)
val DEFAULT_PLAYER_BUTTONS_FULLSCREEN = listOf(
    PlayerButton.CAPTIONS, PlayerButton.LOOP, PlayerButton.PIP, PlayerButton.LOCK, PlayerButton.SETTINGS,
)
val DEFAULT_PLAYER_BUTTONS_FULLSCREEN_BOTTOM = listOf(PlayerButton.SPEED, PlayerButton.QUALITY)

/** What the watch page collapses to: a bar on the dock, or a window that floats over the app. */
@Serializable
enum class MiniPlayer { @SerialName("BAR") BAR, @SerialName("WINDOW") WINDOW }

/** How much colour lies behind the glass on pages that have a wash: glass needs something to bend. */
@Serializable
enum class Wash(val label: String, val strength: Float) { @SerialName("NONE") NONE("None", 0f), @SerialName("SOFT") SOFT("Soft", 1f), @SerialName("VIVID") VIVID("Vivid", 1.7f) }

/** The visual effect the app is drawn in. Layout, shapes and type stay the same in every style. */
@Serializable
enum class VisualStyle(val label: String) {
    @SerialName("LIQUID_GLASS") LIQUID_GLASS("Liquid glass"),
    @SerialName("MATERIAL_YOU") MATERIAL_YOU("Material 3 Expressive"),
    @SerialName("SIMPLE") SIMPLE("Simple"),
}

/** The colour source for Material You: four fixed seeds, a custom wheel colour, or the wallpaper. */
@Serializable
enum class MaterialAccent(val label: String) {
    @SerialName("ORIEL") ORIEL("Coral"),
    @SerialName("AMBER") AMBER("Amber"),
    @SerialName("GREEN") GREEN("Green"),
    @SerialName("BLUE") BLUE("Blue"),
    @SerialName("CUSTOM") CUSTOM("Custom"),
    @SerialName("ADAPTIVE") ADAPTIVE("Adaptive"),
}

@Serializable
enum class ThemeMode(val label: String) { @SerialName("SYSTEM") SYSTEM("Follow phone"), @SerialName("DARK") DARK("Dark"), @SerialName("LIGHT") LIGHT("Light") }

/**
 * The one colour in an otherwise black-and-white app: what's on, what's picked. [GRAPHITE] is
 * none at all (white on dark, black on light), as Oriel was before it had the choice.
 */
@Serializable
enum class Accent(val label: String) {
    /** Coral, the default. */
    @SerialName("ORIEL") ORIEL("Coral"),
    @SerialName("AMBER") AMBER("Amber"), @SerialName("GREEN") GREEN("Green"), @SerialName("BLUE") BLUE("Blue"),
    @SerialName("INDIGO") INDIGO("Indigo"), @SerialName("PINK") PINK("Pink"), @SerialName("GRAPHITE") GRAPHITE("Graphite"),
}

@Serializable
data class SettingsState(
    // Quality
    val videoWifi: VideoQuality = VideoQuality.AUTO,
    val videoCellular: VideoQuality = VideoQuality.AUTO,
    val audioQuality: AudioQuality = AudioQuality.HIGH,
    val dataSaver: Boolean = false,
    val transport: Transport = Transport.AUTO,
    /** Read once, into the account signed in when profiles came: Premium is now each account's ([app.pluto.data.Profile.premiumFormats]). Kept so older settings still read. */
    val premium: Boolean = false,
    // Playback
    val backgroundPlay: Boolean = true,
    val autoPip: Boolean = true,
    val miniPlayer: MiniPlayer = MiniPlayer.BAR,
    val autoplay: Boolean = true,
    val defaultSpeed: Float = 1f,
    /** The speed last picked in a player; when set it carries over sessions instead of [defaultSpeed]. */
    val lastSpeed: Float? = null,
    /** How fast the video plays while the finger is held on it, 1.25x to 4x. */
    val holdSpeed: Float = 2f,
    /** Shorts keep playing with the screen off or the app in the background. */
    val shortsBackgroundPlay: Boolean = true,
    /** Offer copy link at the current time in the player and item menus. */
    val shareWithTimestamp: Boolean = false,
    /** The buttons shown on the player's top row, in order. */
    val playerButtonsPortrait: List<PlayerButton> = DEFAULT_PLAYER_BUTTONS_PORTRAIT,
    val playerButtonsFullscreen: List<PlayerButton> = DEFAULT_PLAYER_BUTTONS_FULLSCREEN,
    /** The player's bottom row, in order. Defaults to speed and quality. */
    val playerButtonsPortraitBottom: List<PlayerButton> = DEFAULT_PLAYER_BUTTONS_PORTRAIT_BOTTOM,
    val playerButtonsFullscreenBottom: List<PlayerButton> = DEFAULT_PLAYER_BUTTONS_FULLSCREEN_BOTTOM,
    /** Show the 10-second skip arrows beside play/pause; double tap still seeks when hidden. */
    val showSkipButton: Boolean = true,
    /** The first-launch quick tour has been seen or skipped. */
    val quickTourSeen: Boolean = false,
    val captions: Boolean = false,
    val captionLanguage: String? = null,
    // Caption appearance. Defaults preserve the previous player renderer.
    val captionSize: CaptionSize = CaptionSize.MEDIUM,
    val captionLook: CaptionLook = CaptionLook.CLASSIC,
    val captionColor: CaptionColor = CaptionColor.WHITE,
    val resumePlayback: Boolean = true,
    val doubleTapSeekSec: Int = 10,
    /** Fullscreen left/right vertical swipes control brightness and volume. */
    val sideSwipes: Boolean = true,
    /** Soft glow around the video edges in landscape fullscreen. */
    val ambientLight: Boolean = true,
    /** The brightness last set by a fullscreen swipe, restored next time fullscreen opens. */
    val lastBrightness: Float? = null,
    /** The quality last picked in a player, restored on later videos and app restarts. */
    val lastQualityHeight: Int? = null,
    // Start videos in the language they were made in, not YouTube's dub (often a machine one) in the app's language.
    val preferOriginalAudio: Boolean = true,
    // AI assistant (off until the person adds a provider key in Settings > Pluto)
    val aiEnabled: Boolean = false,
    val aiProvider: String = "OpenAI",
    val aiModel: String = "gpt-4o-mini",
    // Community extras
    val sponsorBlock: Boolean = true,
    val sponsorCategories: Set<String> = SponsorBlock.DEFAULT_CATEGORIES,
    val returnDislike: Boolean = true,
    // Library
    val pauseHistory: Boolean = false,
    val pauseSearchHistory: Boolean = false,
    val persistQueue: Boolean = true,
    val streamCacheMb: Int = 1024,
    // Appearance
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val visualStyle: VisualStyle = VisualStyle.LIQUID_GLASS,
    /** The style picker has been shown for this installed version. */
    val stylePromptVersionCode: Int = 0,
    /** The Material You colour source; the Liquid glass and Simple styles use [accent]. */
    val materialAccent: MaterialAccent = MaterialAccent.ORIEL,
    /** The colour picked on the wheel for [MaterialAccent.CUSTOM], as opaque ARGB. */
    val materialCustomArgb: Int = 0xFFF0653F.toInt(),
    val accent: Accent = Accent.ORIEL,
    /** Cute launcher and header icon: style name, or DEFAULT for the classic sphere. */
    val appIconStyle: String = "DEFAULT",
    val appIconHue: Float = 242f,
    val appIconSaturation: Float = 0.66f,
    val appIconBackdrop: String = "OBSIDIAN",
    val appIconMood: String = "Pluto Dusk",
    val appIconFace: Boolean = true,
    val wash: Wash = Wash.SOFT,
    // Dark pages in pure black; off, a near-black that glass and panes lift off more gently.
    val trueBlack: Boolean = true,
    val feedLayout: FeedLayout = FeedLayout.MIXED,
    val homeLayout: HomeLayout = HomeLayout.PLUTO,
    /** Shorts on Home; off hides their shelf there, while Search and subscriptions keep them. */
    val homeShorts: Boolean = true,
    /** Show playlists in Home suggestions; off, they still show in search. */
    val homePlaylists: Boolean = true,
    val liquidGlass: Boolean = true,
    // Interactions that stretch and morph like liquid.
    val liquidMotion: Boolean = true,
    val reduceAnimation: Boolean = false,
    val reduceBlur: Boolean = false,
    val highRefreshRate: Boolean = true,
    // Region & network
    /** Interface language; English stays the default. */
    val appLanguage: String = "en",
    /** SAF folder for downloads; empty saves to Downloads/Pluto. */
    val downloadFolder: String = "",
    val downloadFolderName: String = "",
    val country: String? = null,
    val language: String? = null,
    val prefetchNext: Boolean = true,
    // Hints
    val signInBannerDismissed: Boolean = false,
    /** The update pill was dismissed for this version. */
    val dismissedUpdateVersionCode: Int = 0,
    // Privacy: anonymous usage counts; null until asked, off unless the person says yes.
    val telemetry: Boolean? = null,
) {
    val prefetching: Boolean get() = prefetchNext && !dataSaver
}

/**
 * App settings, one JSON document in SharedPreferences.
 *
 * Read synchronously ([current]) from playback threads that can't suspend, and
 * observed as a flow from the UI. A single document means new fields arrive
 * with their defaults; the document carries a [Schema] version for changes
 * that need more than that. Every value is written, defaults included, so a
 * choice the person made stays theirs when a later release changes a default.
 */
class Settings(private val context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<SettingsState> = _state.asStateFlow()
    val current: SettingsState get() = _state.value

    private fun load(): SettingsState {
        val text = prefs.getString(KEY, null) ?: return SettingsState()
        val doc = runCatching { AppJson.parseToJsonElement(text).jsonObject }.getOrElse { e ->
            CrashLog.nonFatal(context, "Settings parse", e)
            // Nothing could be kept. The usage-counts question may have been answered: off, rather than asking again.
            return SettingsState(telemetry = false).also { store(it, now = true) }
        }
        val from = Schema.SETTINGS.version(doc)
        val (state, partial) = decode(Schema.SETTINGS.read(doc)) { CrashLog.nonFatal(context, "Settings decode", it) }
        // Brought up to date and written back at once, so the next launch reads the current shape.
        if (from < Schema.SETTINGS.current || partial) store(state, now = true)
        return state
    }

    fun update(transform: (SettingsState) -> SettingsState) = synchronized(this) {
        val next = transform(_state.value)
        _state.value = next
        store(next)
    }

    private fun store(state: SettingsState, now: Boolean = false) {
        synchronized(this) { prefs.edit(commit = now) { putString(KEY, encode(state)) } }
    }

    /**
     * The chosen height for this network. Auto is the screen's, as far as the decoders keep up,
     * or 480 with the data saver; the adaptive picker handles the link's speed.
     */
    fun videoHeight(metered: Boolean): Int {
        val s = current
        val choice = if (metered) s.videoCellular else s.videoWifi
        return choice.height ?: when {
            s.dataSaver -> 480
            else -> autoHeight
        }
    }

    /** Whether this network's quality setting is Auto rather than a fixed height. */
    fun isAuto(metered: Boolean): Boolean = (if (metered) current.videoCellular else current.videoWifi).height == null

    private val autoHeight: Int by lazy { VideoCaps.autoHeight(context) }

    /** Whether HLS should play its low-bitrate audio: Sound quality on Low, or the data saver on mobile data. */
    fun lowAudio(metered: Boolean): Boolean = streamQuality(metered) == StreamQuality.LOW

    fun streamQuality(metered: Boolean): StreamQuality = when {
        current.dataSaver && metered -> StreamQuality.LOW
        else -> current.audioQuality.stream
    }

    companion object {
        private const val KEY = "state"

        /** Writes defaults too: see the class comment. */
        private val StoreJson = Json(AppJson) { encodeDefaults = true }

        internal fun encode(state: SettingsState): String =
            Schema.SETTINGS.write(StoreJson.encodeToJsonElement(SettingsState.serializer(), state).jsonObject).toString()

        /**
         * [doc] as settings. A value that can't be read costs only itself: the rest, the
         * answer to the usage-counts question above all, is kept. The second value says
         * whether anything was dropped.
         */
        internal fun decode(doc: JsonObject, onError: (Throwable) -> Unit = {}): Pair<SettingsState, Boolean> {
            runCatching { return AppJson.decodeFromJsonElement(SettingsState.serializer(), doc).migrateRows(doc) to false }.onFailure(onError)
            val good = doc.filter { (k, v) -> runCatching { AppJson.decodeFromJsonElement(SettingsState.serializer(), JsonObject(mapOf(k to v))) }.isSuccess }
            val state = runCatching { AppJson.decodeFromJsonElement(SettingsState.serializer(), JsonObject(good)) }.getOrDefault(SettingsState())
            // An answer that was there but can't be read counts as no, rather than asking again.
            return (if (state.telemetry == null && "telemetry" in doc) state.copy(telemetry = false) else state).migrateRows(doc) to true
        }

        /**
         * A layout saved before the editor had two rows kept its buttons in one list. Put that
         * list on the top row, and keep only the bottom-row buttons it did not already carry.
         */
        private fun SettingsState.migrateRows(doc: JsonObject): SettingsState {
            var s = this
            if ("playerButtonsPortraitBottom" !in doc) {
                val bottom = DEFAULT_PLAYER_BUTTONS_PORTRAIT_BOTTOM.filterNot { it in s.playerButtonsPortrait }
                s = s.copy(playerButtonsPortraitBottom = bottom)
            }
            if ("playerButtonsFullscreenBottom" !in doc) {
                val bottom = DEFAULT_PLAYER_BUTTONS_FULLSCREEN_BOTTOM.filterNot { it in s.playerButtonsFullscreen }
                s = s.copy(playerButtonsFullscreenBottom = bottom)
            }
            return s
        }

    }
}
