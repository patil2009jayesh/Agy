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
    fun localStatus(name:String):String = when(name){
        "battery" -> battery().let { b ->
            val temp=if(b.isNull("temperature_c"))"" else " · "+b.optString("temperature_c")+" °C"
            b.optString("percent")+"% · "+b.optString("status").replace('_',' ')+temp+" · "+b.optString("plugged")
        }
        "wifi" -> wifi().let { w ->
            if(!w.optBoolean("enabled"))"Wi-Fi off" else if(!w.optBoolean("connected"))"Wi-Fi disconnected"
            else listOfNotNull(w.optString("ssid").takeUnless { it=="permission_required" || it=="null" || it.isBlank() }?:"Wi-Fi connected",
                if(w.isNull("rssi"))null else w.optString("rssi")+" dBm",
                if(w.isNull("link_speed_mbps"))null else w.optString("link_speed_mbps")+" Mbps",
                if(w.isNull("ip_address"))null else w.optString("ip_address")).joinToString(" · ")
        }
        "network" -> network().let { it.optString("transport")+" · "+if(it.optBoolean("validated"))"Internet verified" else "Internet unverified" }
        "audio" -> audio().let { "Media "+it.optString("media_volume")+"/"+it.optString("media_max")+" · Ringer "+it.optString("ringer") }
        "display" -> display().let { it.optString("app_width_px")+" × "+it.optString("app_height_px")+" · "+it.optString("density_dpi")+" dpi" }
        "time" -> java.time.ZonedDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM yyyy · HH:mm z"))
        else -> "Unknown phone status"
    }

    fun network(): JSONObject {
        val cm = checkNotNull(app.getSystemService(ConnectivityManager::class.java))
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val transport = when {
            caps == null -> "offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "vpn"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            else -> "other"
        }
        return JSONObject().put("transport",transport)
            .put("validated",caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)==true)
            .put("captive_portal",caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)==true)
            .put("metered",if(caps!=null)cm.isActiveNetworkMetered else JSONObject.NULL)
    }

    fun audio(): JSONObject {
        val audio=checkNotNull(app.getSystemService(android.media.AudioManager::class.java))
        val music=android.media.AudioManager.STREAM_MUSIC
        val mode=when(audio.ringerMode){
            android.media.AudioManager.RINGER_MODE_SILENT -> "silent"
            android.media.AudioManager.RINGER_MODE_VIBRATE -> "vibrate"
            else -> "normal"
        }
        return JSONObject().put("ringer",mode).put("media_volume",audio.getStreamVolume(music))
            .put("media_max",audio.getStreamMaxVolume(music)).put("media_playing",audio.isMusicActive)
    }

    fun display(): JSONObject {
        val metrics=app.resources.displayMetrics
        val power=app.getSystemService(android.os.PowerManager::class.java)
        return JSONObject().put("app_width_px",metrics.widthPixels).put("app_height_px",metrics.heightPixels)
            .put("density_dpi",metrics.densityDpi).put("font_scale",app.resources.configuration.fontScale.toDouble())
            .put("power_saver",power?.isPowerSaveMode==true)
    }

    fun time(): JSONObject {
        val now=java.time.ZonedDateTime.now()
        return JSONObject().put("local_time",now.toOffsetDateTime().toString())
            .put("zone",now.zone.id).put("day",now.dayOfWeek.name)
            .put("uptime_seconds",android.os.SystemClock.elapsedRealtime()/1000)
    }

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
