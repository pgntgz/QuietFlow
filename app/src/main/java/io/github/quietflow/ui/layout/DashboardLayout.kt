package io.github.quietflow.ui.layout

import androidx.compose.runtime.Immutable
import io.github.quietflow.ui.theme.MediaWidgetPosition

enum class CardSize(val label: String, val span: Int) {
    LARGE("大卡", 2),
    COMPACT("紧凑", 2),
    SQUARE("方砖", 1),
}

enum class DashboardModuleId(
    val title: String,
    val supportedSizes: List<CardSize>,
    val defaultTab: Int,
    val defaultSize: CardSize,
) {
    HERO_DEVICE("耳机主视觉", listOf(CardSize.LARGE, CardSize.COMPACT), 0, CardSize.LARGE),
    NOISE_CONTROL("降噪控制", listOf(CardSize.LARGE, CardSize.COMPACT), 0, CardSize.LARGE),
    EQ_PRESET("音效设定", listOf(CardSize.LARGE, CardSize.COMPACT), 0, CardSize.LARGE),
    LATENCY_CONTROL("游戏与极速模式", listOf(CardSize.LARGE, CardSize.SQUARE), 0, CardSize.LARGE),

    MEDIA_CONTROL("媒体控制", listOf(CardSize.LARGE, CardSize.COMPACT, CardSize.SQUARE), 1, CardSize.LARGE),
    MEDIA_VOLUME("媒体音量", listOf(CardSize.LARGE, CardSize.COMPACT, CardSize.SQUARE), 1, CardSize.LARGE),
    CONTROL_LOCK("控制权锁定", listOf(CardSize.LARGE, CardSize.SQUARE), 1, CardSize.LARGE),
    CHANNEL_CONTENTION("官方应用协同", listOf(CardSize.LARGE, CardSize.SQUARE), 1, CardSize.LARGE),
    SHUTDOWN_TIMER("定时关机", listOf(CardSize.LARGE), 1, CardSize.LARGE),
    PROMPT_VOLUME("提示音量", listOf(CardSize.LARGE), 1, CardSize.LARGE),
    DEVICE_SHORTCUTS("自动化与适配", listOf(CardSize.LARGE), 1, CardSize.LARGE),
}

@Immutable
data class ModulePlacement(
    val id: DashboardModuleId,
    val size: CardSize,
    val visible: Boolean = true,
)

@Immutable
data class DashboardLayoutConfig(
    val audioModules: List<ModulePlacement>,
    val deviceModules: List<ModulePlacement>,
) {
    fun modulesForTab(tab: Int): List<ModulePlacement> =
        if (tab == 0) audioModules else deviceModules

    fun cycleSize(tab: Int, id: DashboardModuleId): DashboardLayoutConfig {
        val supported = id.supportedSizes
        if (supported.size <= 1) return this
        val updater: (List<ModulePlacement>) -> List<ModulePlacement> = { list ->
            list.map { item ->
                if (item.id == id) {
                    val idx = supported.indexOf(item.size).coerceAtLeast(0)
                    item.copy(size = supported[(idx + 1) % supported.size])
                } else {
                    item
                }
            }
        }
        return if (tab == 0) {
            copy(audioModules = updater(audioModules))
        } else {
            copy(deviceModules = updater(deviceModules))
        }
    }

    fun toggleVisible(tab: Int, id: DashboardModuleId): DashboardLayoutConfig {
        val updater: (List<ModulePlacement>) -> List<ModulePlacement> = { list ->
            list.map { if (it.id == id) it.copy(visible = !it.visible) else it }
        }
        return if (tab == 0) {
            copy(audioModules = updater(audioModules))
        } else {
            copy(deviceModules = updater(deviceModules))
        }
    }

    fun moveModule(tab: Int, id: DashboardModuleId, delta: Int): DashboardLayoutConfig {
        val current = modulesForTab(tab).toMutableList()
        val index = current.indexOfFirst { it.id == id }
        if (index < 0) return this
        val target = (index + delta).coerceIn(0, current.lastIndex)
        if (target == index) return this
        val item = current.removeAt(index)
        current.add(target, item)
        return if (tab == 0) copy(audioModules = current) else copy(deviceModules = current)
    }

    fun syncWithMediaWidgetPosition(position: MediaWidgetPosition): DashboardLayoutConfig {
        val existingMedia = (audioModules + deviceModules)
            .firstOrNull { it.id == DashboardModuleId.MEDIA_CONTROL }
            ?: ModulePlacement(DashboardModuleId.MEDIA_CONTROL, CardSize.LARGE, visible = true)

        val cleanAudio = audioModules.filterNot { it.id == DashboardModuleId.MEDIA_CONTROL }.toMutableList()
        val cleanDevice = deviceModules.filterNot { it.id == DashboardModuleId.MEDIA_CONTROL }.toMutableList()

        return when (position) {
            MediaWidgetPosition.OFF -> {
                cleanDevice.add(0, existingMedia.copy(visible = false))
                copy(audioModules = cleanAudio, deviceModules = cleanDevice)
            }
            MediaWidgetPosition.AUDIO_TOP -> {
                cleanAudio.add(0, existingMedia.copy(visible = true))
                copy(audioModules = cleanAudio, deviceModules = cleanDevice)
            }
            MediaWidgetPosition.AUDIO_BOTTOM -> {
                cleanAudio.add(existingMedia.copy(visible = true))
                copy(audioModules = cleanAudio, deviceModules = cleanDevice)
            }
            MediaWidgetPosition.DEVICE_TOP -> {
                cleanDevice.add(0, existingMedia.copy(visible = true))
                copy(audioModules = cleanAudio, deviceModules = cleanDevice)
            }
        }
    }

    fun deriveMediaWidgetPosition(fallbackLast: MediaWidgetPosition): MediaWidgetPosition {
        val audioIdx = audioModules.indexOfFirst { it.id == DashboardModuleId.MEDIA_CONTROL }
        if (audioIdx >= 0) {
            val mod = audioModules[audioIdx]
            if (!mod.visible) return MediaWidgetPosition.OFF
            return if (audioIdx <= audioModules.size / 2) {
                MediaWidgetPosition.AUDIO_TOP
            } else {
                MediaWidgetPosition.AUDIO_BOTTOM
            }
        }
        val deviceMod = deviceModules.firstOrNull { it.id == DashboardModuleId.MEDIA_CONTROL }
        if (deviceMod != null) {
            return if (deviceMod.visible) MediaWidgetPosition.DEVICE_TOP else MediaWidgetPosition.OFF
        }
        return fallbackLast.takeIf { it != MediaWidgetPosition.OFF } ?: MediaWidgetPosition.DEVICE_TOP
    }

    companion object {
        fun default(): DashboardLayoutConfig {
            val audio = DashboardModuleId.entries
                .filter { it.defaultTab == 0 }
                .map { ModulePlacement(it, it.defaultSize, visible = true) }
            val device = DashboardModuleId.entries
                .filter { it.defaultTab == 1 }
                .map { ModulePlacement(it, it.defaultSize, visible = true) }
            return DashboardLayoutConfig(audioModules = audio, deviceModules = device)
        }

        fun encode(list: List<ModulePlacement>): String {
            return list.joinToString(",") { "${it.id.name}:${it.size.name}:${if (it.visible) 1 else 0}" }
        }

        fun decode(rawAudio: String?, rawDevice: String?): DashboardLayoutConfig {
            val defaults = default()
            if (rawAudio.isNullOrBlank() && rawDevice.isNullOrBlank()) return defaults

            val parsedAudio = parseList(rawAudio)
            val parsedDevice = parseList(rawDevice)
            val seen = mutableSetOf<DashboardModuleId>()

            val finalAudio = mutableListOf<ModulePlacement>()
            for (item in parsedAudio) {
                if (seen.add(item.id)) finalAudio.add(item)
            }
            val finalDevice = mutableListOf<ModulePlacement>()
            for (item in parsedDevice) {
                if (seen.add(item.id)) finalDevice.add(item)
            }

            // Reconcile any newly introduced modules into their default tab
            for (id in DashboardModuleId.entries) {
                if (id !in seen) {
                    val placement = ModulePlacement(id, id.defaultSize, visible = true)
                    if (id.defaultTab == 0) finalAudio.add(placement) else finalDevice.add(placement)
                }
            }
            return DashboardLayoutConfig(audioModules = finalAudio, deviceModules = finalDevice)
        }

        private fun parseList(raw: String?): List<ModulePlacement> {
            if (raw.isNullOrBlank()) return emptyList()
            return raw.split(',').mapNotNull { token ->
                val parts = token.split(':')
                if (parts.size != 3) return@mapNotNull null
                val id = DashboardModuleId.entries.firstOrNull { it.name == parts[0] } ?: return@mapNotNull null
                val rawSize = CardSize.entries.firstOrNull { it.name == parts[1] } ?: id.defaultSize
                val validSize = if (rawSize in id.supportedSizes) rawSize else id.defaultSize
                val visible = parts[2] != "0"
                ModulePlacement(id = id, size = validSize, visible = visible)
            }
        }
    }
}
