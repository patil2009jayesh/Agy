package com.rkjstudio.antigravitymobile

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import org.json.JSONObject
import java.net.Inet4Address

class DeviceInfoProvider(private val app: Context) {
    fun battery(): JSONObject {
        val i = checkNotNull(app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
        fun extra(key: String) = i.getIntExtra(key, -1)
        val scale = extra(BatteryManager.EXTRA_SCALE)
        val level = extra(BatteryManager.EXTRA_LEVEL)
        val status = when (extra(BatteryManager.EXTRA_STATUS)) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "charging"
            BatteryManager.BATTERY_STATUS_FULL -> "full"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "discharging"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "not_charging"
            else -> "unknown"
        }
        val source = when (extra(BatteryManager.EXTRA_PLUGGED)) {
            0 -> "none"
            BatteryManager.BATTERY_PLUGGED_AC -> "ac"
            BatteryManager.BATTERY_PLUGGED_USB -> "usb"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "wireless"
            else -> "unknown"
        }
        return JSONObject().put("percent", if (scale > 0 && level >= 0) level * 100 / scale else -1)
            .put("charging", status == "charging" || status == "full").put("status", status)
            .put("temperature_c", if (i.hasExtra(BatteryManager.EXTRA_TEMPERATURE))
                extra(BatteryManager.EXTRA_TEMPERATURE) / 10.0 else JSONObject.NULL)
            .put("plugged", source)
    }

    @Suppress("DEPRECATION")
    fun wifi(): JSONObject {
        val wifi = checkNotNull(app.getSystemService(WifiManager::class.java))
        val cm = checkNotNull(app.getSystemService(ConnectivityManager::class.java))
        val network = cm.allNetworks.firstOrNull {
            cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true &&
                cm.getNetworkInfo(it)?.isConnected == true
        }
        val info = if (network != null) try { wifi.connectionInfo } catch (_: SecurityException) { null } else null
        val ip = network?.let { cm.getLinkProperties(it) }?.linkAddresses
            ?.map { it.address }?.firstOrNull { it is Inet4Address }?.hostAddress
        val granted = app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val ssid = if (!granted) "permission_required" else info?.ssid?.removeSurrounding("\"")
            ?.takeUnless { it == "<unknown ssid>" || it.isBlank() }
        return JSONObject().put("enabled", wifi.isWifiEnabled).put("connected", network != null)
            .put("ssid", ssid ?: JSONObject.NULL).put("ip_address", ip ?: JSONObject.NULL)
            .put("rssi", info?.rssi?.takeIf { it in -126..0 } ?: JSONObject.NULL)
            .put("link_speed_mbps", info?.linkSpeed?.takeIf { it > 0 } ?: JSONObject.NULL)
    }
}
