package com.ayer.starradio.ui.theme

import com.ayer.starradio.data.ThemeSkin

/**
 * 角色皮肤描述：一个角色主题 = 界面配色皮肤 + 可选的桌面图标皮肤。
 * 未来新增艾耶尔角色主题时，只需在 [CharacterSkinRegistry] 注册新的描述并补充对应配色/资源。
 */
data class CharacterSkinDescriptor(
    /** 稳定标识，用于持久化与后续扩展 */
    val id: String,
    val displayName: String,
    val subtitle: String,
    /** 对应的已实现主题皮肤；预留槽位为 null */
    val skin: ThemeSkin?,
    /** 预览渐变色（ARGB） */
    val previewColors: List<Long>,
    /** 点缀色（ARGB） */
    val accentColor: Long,
    val available: Boolean,
)

object CharacterSkinRegistry {
    val STAR_RADIO_DEFAULT = CharacterSkinDescriptor(
        id = "star_radio_default",
        displayName = "星音常态",
        subtitle = "冰蓝 · 银白 · 浅金 液态玻璃",
        skin = ThemeSkin.DEFAULT,
        previewColors = listOf(0xFFEAF4FF, 0xFFBFE0FF, 0xFF7FB8F0),
        accentColor = 0xFF2F7FE0,
        available = true,
    )

    val SLETIA = CharacterSkinDescriptor(
        id = "sletia",
        displayName = "斯蕾缇娅",
        subtitle = "紫金夜幕 · 深红蔷薇点缀",
        skin = ThemeSkin.SLETIA,
        previewColors = listOf(0xFFB0A8F1, 0xFF8A72D0, 0xFF4C327F),
        accentColor = 0xFFD92B4B,
        available = true,
    )

    /** 已上线皮肤 */
    val released: List<CharacterSkinDescriptor> = listOf(STAR_RADIO_DEFAULT, SLETIA)

    /** 预留扩展槽位（仅展示预告，不触发任何主题或图标切换） */
    val upcomingSlots: List<CharacterSkinDescriptor> = listOf(
        CharacterSkinDescriptor(
            id = "coming_soon",
            displayName = "更多艾耶尔角色主题 · 敬请期待",
            subtitle = "预留扩展槽位",
            skin = null,
            previewColors = listOf(0x33FFFFFF, 0x22FFFFFF, 0x11FFFFFF),
            accentColor = 0xFFB9C6DA,
            available = false,
        ),
    )

    val all: List<CharacterSkinDescriptor> get() = released + upcomingSlots

    fun descriptorFor(skin: ThemeSkin): CharacterSkinDescriptor =
        released.firstOrNull { it.skin == skin } ?: STAR_RADIO_DEFAULT

    const val UPCOMING_MESSAGE = "更多艾耶尔角色主题正在筹备中，后续版本将通过皮肤扩展槽位陆续上线，敬请期待～"
}
