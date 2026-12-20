package com.ayer.starradio.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * 国内 Android 设备经常因为无法访问 connectivitycheck.gstatic.com 而拿不到
 * [NetworkCapabilities.NET_CAPABILITY_VALIDATED]。有 INTERNET 能力即视为可联网。
 */
object NetworkAvailability {
    fun hasInternet(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return isUsable(caps)
    }

    fun isUsable(caps: NetworkCapabilities): Boolean {
        if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return true
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
