package io.github.quietflow.ui.theme

import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import io.github.quietflow.ui.layout.DashboardLayoutConfig

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色"),
}

enum class ColorSeed(val label: String, val previewHex: Long) {
    OCEAN("静谧青", 0xFF006874),
    INDIGO("雾夜蓝", 0xFF395BA9),
    FOREST("苔藓绿", 0xFF2E6B47),
    CLAY("陶土暖", 0xFF8C4A27),
    MONO("极简灰", 0xFF525860),
}

enum class TransitionStyle(val label: String) {
    SLIDE("流畅翻页"),
    FADE("轻盈淡入"),
    NONE("关闭动画"),
}

enum class MediaWidgetPosition(val label: String) {
    OFF("关闭"),
    AUDIO_TOP("音频页顶部"),
    AUDIO_BOTTOM("音频页底部"),
    DEVICE_TOP("设备页顶部"),
}

enum class ControlOptionStyle(val label: String) {
    MULTI_ROW("标准多行"),
    SINGLE_ROW_ICON_LABEL("单排图文"),
    SINGLE_ROW_ICON_ONLY("单排图标"),
}

@Immutable
data class AppearancePreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val colorSeed: ColorSeed = ColorSeed.OCEAN,
    val pureBlackDark: Boolean = false,
    val transitionStyle: TransitionStyle = TransitionStyle.SLIDE,
    val swipeNavigationEnabled: Boolean = true,
    val showAcousticField: Boolean = true,
    val mediaWidgetPosition: MediaWidgetPosition = MediaWidgetPosition.DEVICE_TOP,
    val lastEnabledMediaWidgetPosition: MediaWidgetPosition = MediaWidgetPosition.DEVICE_TOP,
    val autoUpdateCheckEnabled: Boolean = true,
    val controlOptionStyle: ControlOptionStyle = ControlOptionStyle.MULTI_ROW,
    val dashboardLayout: DashboardLayoutConfig = DashboardLayoutConfig.default(),
)

object AppearanceStore {
    private const val KEY_THEME_MODE = "appearance_theme_mode"
    private const val KEY_DYNAMIC_COLOR = "appearance_dynamic_color"
    private const val KEY_COLOR_SEED = "appearance_color_seed"
    private const val KEY_PURE_BLACK = "appearance_pure_black"
    private const val KEY_TRANSITION = "appearance_transition"
    private const val KEY_SWIPE_NAV = "appearance_swipe_nav"
    private const val KEY_ACOUSTIC_FIELD = "appearance_acoustic_field"
    private const val KEY_MEDIA_WIDGET_POS = "appearance_media_widget_pos"
    private const val KEY_LAST_MEDIA_WIDGET_POS = "appearance_last_media_widget_pos"
    private const val KEY_AUTO_UPDATE_CHECK = "appearance_auto_update_check"
    private const val KEY_CONTROL_OPTION_STYLE = "appearance_control_option_style"
    private const val KEY_DASHBOARD_AUDIO_LAYOUT = "dashboard_audio_layout"
    private const val KEY_DASHBOARD_DEVICE_LAYOUT = "dashboard_device_layout"

    fun load(prefs: SharedPreferences): AppearancePreferences {
        val themeName = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        val seedName = prefs.getString(KEY_COLOR_SEED, ColorSeed.OCEAN.name)
        val transName = prefs.getString(KEY_TRANSITION, TransitionStyle.SLIDE.name)
        val mediaPosName = prefs.getString(KEY_MEDIA_WIDGET_POS, MediaWidgetPosition.DEVICE_TOP.name)
        val lastMediaPosName = prefs.getString(KEY_LAST_MEDIA_WIDGET_POS, MediaWidgetPosition.DEVICE_TOP.name)

        val mediaPos = MediaWidgetPosition.entries.firstOrNull { it.name == mediaPosName }
            ?: MediaWidgetPosition.DEVICE_TOP
        val lastMediaPos = MediaWidgetPosition.entries
            .firstOrNull { it.name == lastMediaPosName && it != MediaWidgetPosition.OFF }
            ?: MediaWidgetPosition.DEVICE_TOP
        val optionStyleName = prefs.getString(KEY_CONTROL_OPTION_STYLE, ControlOptionStyle.MULTI_ROW.name)
        val optionStyle = ControlOptionStyle.entries.firstOrNull { it.name == optionStyleName }
            ?: ControlOptionStyle.MULTI_ROW

        return AppearancePreferences(
            themeMode = ThemeMode.entries.firstOrNull { it.name == themeName } ?: ThemeMode.SYSTEM,
            dynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, true),
            colorSeed = ColorSeed.entries.firstOrNull { it.name == seedName } ?: ColorSeed.OCEAN,
            pureBlackDark = prefs.getBoolean(KEY_PURE_BLACK, false),
            transitionStyle = TransitionStyle.entries.firstOrNull { it.name == transName } ?: TransitionStyle.SLIDE,
            swipeNavigationEnabled = prefs.getBoolean(KEY_SWIPE_NAV, true),
            showAcousticField = prefs.getBoolean(KEY_ACOUSTIC_FIELD, true),
            mediaWidgetPosition = mediaPos,
            lastEnabledMediaWidgetPosition = lastMediaPos,
            autoUpdateCheckEnabled = prefs.getBoolean(KEY_AUTO_UPDATE_CHECK, true),
            controlOptionStyle = optionStyle,
            dashboardLayout = DashboardLayoutConfig.decode(
                prefs.getString(KEY_DASHBOARD_AUDIO_LAYOUT, null),
                prefs.getString(KEY_DASHBOARD_DEVICE_LAYOUT, null),
            ),
        )
    }

    fun save(prefs: SharedPreferences, value: AppearancePreferences) {
        val safeLast = if (value.mediaWidgetPosition != MediaWidgetPosition.OFF) {
            value.mediaWidgetPosition
        } else if (value.lastEnabledMediaWidgetPosition != MediaWidgetPosition.OFF) {
            value.lastEnabledMediaWidgetPosition
        } else {
            MediaWidgetPosition.DEVICE_TOP
        }
        prefs.edit()
            .putString(KEY_THEME_MODE, value.themeMode.name)
            .putBoolean(KEY_DYNAMIC_COLOR, value.dynamicColor)
            .putString(KEY_COLOR_SEED, value.colorSeed.name)
            .putBoolean(KEY_PURE_BLACK, value.pureBlackDark)
            .putString(KEY_TRANSITION, value.transitionStyle.name)
            .putBoolean(KEY_SWIPE_NAV, value.swipeNavigationEnabled)
            .putBoolean(KEY_ACOUSTIC_FIELD, value.showAcousticField)
            .putString(KEY_MEDIA_WIDGET_POS, value.mediaWidgetPosition.name)
            .putString(KEY_LAST_MEDIA_WIDGET_POS, safeLast.name)
            .putBoolean(KEY_AUTO_UPDATE_CHECK, value.autoUpdateCheckEnabled)
            .putString(KEY_CONTROL_OPTION_STYLE, value.controlOptionStyle.name)
            .putString(KEY_DASHBOARD_AUDIO_LAYOUT, DashboardLayoutConfig.encode(value.dashboardLayout.audioModules))
            .putString(KEY_DASHBOARD_DEVICE_LAYOUT, DashboardLayoutConfig.encode(value.dashboardLayout.deviceModules))
            .apply()
    }
}
