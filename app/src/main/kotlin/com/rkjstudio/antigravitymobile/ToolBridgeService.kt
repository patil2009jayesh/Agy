package com.rkjstudio.antigravitymobile

import android.app.*
import android.content.Intent
import android.os.IBinder
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Base64

class ToolBridgeService : Service() {
    companion object {
        @JvmStatic val workspaceKey = java.util.UUID.randomUUID().toString()
        @Volatile private var workspace: WorkspaceHandler? = null
        @JvmStatic fun bindWorkspace(value:WorkspaceHandler) { workspace=value }
        @Volatile private var secret: String? = null
        @Volatile private var active: LocalToolServer? = null
        @JvmStatic fun discovery() = active?.discovery ?: "MCP • Bridge stopped"
        @JvmStatic fun running() = secret != null
        @JvmStatic @JvmOverloads fun servers(command: String? = null): JSONArray {
            val key = secret ?: return JSONArray()
            active?.resetDiscovery()
            if (command != null) {
                val env = JSONArray().put(JSONObject().put("name", "AGY_DEVICE_TOKEN").put("value", key))
                return JSONArray().put(JSONObject().put("name", "android_device")
                    .put("command", command).put("args", JSONArray()).put("env", env))
            }
            val header = JSONObject().put("name", "X-Agy-Token").put("value", key)
            return JSONArray().put(JSONObject().put("type", "http").put("name", "android_device")
                .put("url", "http://127.0.0.1:8765/mcp").put("headers", JSONArray().put(header)))
        }
    }
    private var server: LocalToolServer? = null
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") {
            stopSelf()
            return START_NOT_STICKY
        }
        if (server != null) return START_STICKY
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(NotificationChannel("tools", "Device tools", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 81, Intent(this, javaClass).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(this, 82, packageManager.getLaunchIntentForPackage(packageName)!!,
            PendingIntent.FLAG_IMMUTABLE)
        startForeground(81, Notification.Builder(this, "tools").setContentTitle("Antigravity • Device tools")
            .setSmallIcon(android.R.drawable.stat_notify_sync).setContentText("Device tools on • Share screen text from Agy")
            .setOngoing(true).setContentIntent(open).addAction(Notification.Action.Builder(null, "Stop", stop).build()).build())
        val device = DeviceInfoProvider(applicationContext)
        val key = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) })
        val local = LocalToolServer(key) {
            when (it) {
                "network" -> device.network()
                "audio" -> device.audio()
                "display" -> device.display()
                "time" -> device.time()
                "battery" -> device.battery()
                "wifi" -> device.wifi()
                "screen" -> AntigravityAccessibilityService.read()
                else -> error("Unknown device tool")
            }
        }
        local.workspaceKey=workspaceKey
        local.workspace=WorkspaceHandler { name,args ->
            if (!running()) JSONObject().put("error","bridge_stopped")
            else workspace?.call(name,args) ?: JSONObject().put("error","Open Agy to connect files and GitHub.")
        }
        local.liveRead={AntigravityAccessibilityService.liveRead()}
        local.action={name,args->
            if(!running()) JSONObject().put("error","bridge_stopped")
            else if(name=="search_youtube") AppIntents.youtube(this,args.getString("query"))
            else if(name=="open_app") AppIntents.launch(this,args.getString("package_name"))
            else if(name=="draft_event") AppIntents.calendar(this,args)
            else if(name=="compose_message") AppIntents.compose(this,args)
            else if(name=="get_device_info"){
                val ram=android.app.ActivityManager.MemoryInfo()
                (getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager).getMemoryInfo(ram)
                JSONObject().put("model",android.os.Build.MODEL).put("android",android.os.Build.VERSION.RELEASE)
                    .put("available_ram_bytes",ram.availMem).put("total_ram_bytes",ram.totalMem)
                    .put("free_storage_bytes",filesDir.usableSpace).put("storage_bytes",filesDir.totalSpace)
            }else AntigravityAccessibilityService.read(name,args)
        }
        return try {
            local.start(5000, true)
            active = local
            server = local
            secret = key
            START_STICKY
        } catch (_: Exception) {
            local.stop()
            Toast.makeText(this, "Cannot start device tools on port 8765", Toast.LENGTH_LONG).show()
            stopSelf()
            START_NOT_STICKY
        }
    }

    override fun onDestroy() {
        secret = null
        active = null
        AntigravityAccessibilityService.cancel()
        server?.stop()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
