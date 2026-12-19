package com.ayer.starradio

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.ayer.starradio.icon.AppIconManager
import com.ayer.starradio.ui.StarRadioRoot

class MainActivity : ComponentActivity() {

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* 拒绝也不影响播放，只是通知栏不显示 */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        setContent { StarRadioRoot() }
    }

    override fun onStop() {
        super.onStop()
        // 仅在真正退到后台（非屏幕旋转/配置变更）时延迟切换桌面图标，防止前台切 alias 被系统强杀
        if (!isChangingConfigurations) {
            val desired = (application as? StarRadioApplication)?.desiredLauncherIcon
            if (desired != null) {
                AppIconManager.applyPendingIconIfNeeded(applicationContext, desired)
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
