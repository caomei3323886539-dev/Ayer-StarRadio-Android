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
 * 始终保证恰好一个 alias 处于启用状态：先启用目标，再禁用另一个。
 * 部分桌面启动器会延迟几秒刷新图标，少数启动器切换瞬间可能短暂移除图标。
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

    /** 返回是否执行成功（已是目标状态也视为成功）。 */
    fun applyIcon(context: Context, skin: ThemeSkin): Boolean = runCatching {
        if (currentIconSkin(context) == skin) return true
        val pm = context.packageManager
        val enable = ComponentName(context.packageName, if (skin == ThemeSkin.SLETIA) ALIAS_SLETIA else ALIAS_DEFAULT)
        val disable = ComponentName(context.packageName, if (skin == ThemeSkin.SLETIA) ALIAS_DEFAULT else ALIAS_SLETIA)
        pm.setComponentEnabledSetting(enable, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        pm.setComponentEnabledSetting(disable, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        true
    }.getOrElse {
        Log.w(TAG, "applyIcon failed", it)
        false
    }
}
