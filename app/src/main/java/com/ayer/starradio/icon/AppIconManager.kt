package com.ayer.starradio.icon

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import com.ayer.starradio.data.ThemeSkin

/**
 * 通过 activity-alias 在两套桌面图标之间切换：
 *  - DEFAULT：常态应用图标（极简原版 Concept U，星音蓝白） → .MainActivityDefault
 *  - SLETIA ：斯蕾缇娅主题皮肤图标（立绘主题色底 Concept U+） → .MainActivitySletia
 *
 * 为避免前台禁用当前 LAUNCHER alias 时被系统立刻杀进程/退出应用，
 * 仅在应用退到后台（MainActivity.onStop 且非配置变更）时调用 [applyPendingIconIfNeeded]。
 * 始终先启用目标 alias，再禁用旧 alias。
 */
object AppIconManager {
    private const val TAG = "AppIconManager"
    private const val ALIAS_DEFAULT = "com.ayer.starradio.MainActivityDefault"
    private const val ALIAS_SLETIA = "com.ayer.starradio.MainActivitySletia"

    fun currentIconSkin(context: Context): ThemeSkin = runCatching {
        val pm = context.packageManager
        val sletiaState = pm.getComponentEnabledSetting(ComponentName(context.packageName, ALIAS_SLETIA))
        if (sletiaState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) ThemeSkin.SLETIA else ThemeSkin.DEFAULT
    }.getOrDefault(ThemeSkin.DEFAULT)

    fun hasPendingChange(context: Context, desired: ThemeSkin): Boolean =
        currentIconSkin(context) != desired

    /** 仅当目标图标与当前已启用的 alias 不一致时才触发 PackageManager 切换。 */
    fun applyPendingIconIfNeeded(context: Context, desired: ThemeSkin): Boolean = runCatching {
        if (currentIconSkin(context) == desired) return true
        val pm = context.packageManager
        val enable = ComponentName(context.packageName, if (desired == ThemeSkin.SLETIA) ALIAS_SLETIA else ALIAS_DEFAULT)
        val disable = ComponentName(context.packageName, if (desired == ThemeSkin.SLETIA) ALIAS_DEFAULT else ALIAS_SLETIA)
        pm.setComponentEnabledSetting(enable, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        pm.setComponentEnabledSetting(disable, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        true
    }.getOrElse {
        Log.w(TAG, "applyPendingIconIfNeeded failed", it)
        false
    }
}
