package com.rkjstudio.antigravitymobile

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Intent
import android.graphics.PixelFormat
import android.os.SystemClock
import android.os.PowerManager
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

// No event text is collected. Only the bubble can start a temporary share.
class AntigravityAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile private var active: AntigravityAccessibilityService? = null
        @JvmStatic fun enabled() = active != null
        fun dismissPending(){active?.pending?.complete(errorResult("quiet_mode"))}
        fun cancel() {
            stopSharing()
            active?.pending?.complete(errorResult("cancelled"))
        }
        @JvmStatic fun stopSharing() {
            active?.apply { turn?.stop();turn=null;indicator=null }
        }
        @JvmStatic fun secondsLeft():Int {
            val service=active?:return 0
            if(!service.visible())stopSharing()
            return service.turn?.seconds(SystemClock.elapsedRealtime())?:0
        }
        // Only the authenticated MCP path can use a live turn. Direct HTTP reads still ask.
        fun liveRead():JSONObject? {
            val service=active?:return null
            val ticket=service.turn?:return null
            val result=CompletableFuture<JSONObject>()
            service.ui.post {
                if(result.isDone)return@post
                val data=try{service.readShared(ticket)}catch(_:RuntimeException){errorResult("screen_unavailable")}
                result.complete(data)
            }
            return try{result.get(3,TimeUnit.SECONDS)}catch(_:Exception){
                result.cancel(false)
                errorResult("screen_unavailable")
            }
        }
        private fun errorResult(code: String) = JSONObject().put("error", code)
        // Called only by the in-app bubble's explicit Send + screen gesture.
        @JvmStatic fun bubbleText(liveIndicator: android.view.View?): JSONObject {
            val service=active ?: return errorResult("accessibility_service_disabled")
            if(!service.unlocked())return errorResult("locked")
            val root=service.applicationRoot() ?: return errorResult("no_active_window")
            return try {
                val pkg=root.packageName.toString()
                val text=service.snapshot(root,pkg).getString("screen_text")
                if(text.isBlank())errorResult("no_visible_text")
                else {
                    if(liveIndicator!=null){
                        service.indicator=liveIndicator
                        if(!service.visible() || root.windowId<0 || service.pending!=null){
                            stopSharing()
                            return errorResult("live_unavailable")
                        }
                        service.turn=ScreenTurn(pkg,root.windowId,SystemClock.elapsedRealtime())
                    }
                    JSONObject().put("package_name",pkg).put("screen_text",text)
                }
            } finally { root.recycle() }
        }

        fun read(action:String="read_screen",args:JSONObject=JSONObject()): JSONObject {
            val service = active ?: return errorResult("accessibility_service_disabled")
            val result = CompletableFuture<JSONObject>()
            service.ui.post { service.request(result,action,args) }
            return try { result.get(24, TimeUnit.SECONDS) }
            catch (_: Exception) { errorResult("approval_timeout") }
            finally { result.cancel(false) }
        }
    }

    @Volatile private var turn:ScreenTurn?=null
    private var indicator:android.view.View?=null

    private fun visible() = indicator?.isShown==true && indicator?.isAttachedToWindow==true &&
        android.provider.Settings.canDrawOverlays(this) && ToolBridgeService.running() && unlocked()

    private fun readShared(ticket:ScreenTurn):JSONObject {
        if(active!==this || turn!==ticket || pending!=null)return errorResult("share_ended")
        val root=applicationRoot() ?:run { stopSharing();return errorResult("no_active_window") }
        try {
            val pkg=root.packageName.toString()
            if(!ticket.permits(pkg,root.windowId,SystemClock.elapsedRealtime(),visible())){
                stopSharing()
                return errorResult("share_ended")
            }
            return snapshot(root,pkg)
        }finally{root.recycle()}
    }

    private val ui = Handler(Looper.getMainLooper())
    private var pending: CompletableFuture<JSONObject>? = null
    override fun onServiceConnected() { active = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val ticket=turn?:return
        if(event?.eventType!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)return
        // On a window transition, check just the foreground identity. Do not traverse the tree.
        try {
            val root=applicationRoot()
            try {
                if(!ticket.permits(root?.packageName?.toString(),root?.windowId?:-1,
                        SystemClock.elapsedRealtime(),visible()))stopSharing()
            }finally{root?.recycle()}
        }catch(_:RuntimeException){stopSharing()}
    }
    override fun onInterrupt() { cancel() }
    override fun onUnbind(intent: Intent?): Boolean {
        if (active === this) { cancel(); active = null }
        return super.onUnbind(intent)
    }

    private fun unlocked() = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false &&
        getSystemService(PowerManager::class.java)?.isInteractive == true

    // A chat overlay or IME can own accessibility focus during dismissal.
    // Only use a foreground application window. Never fall back to another app in the stack.
    private fun applicationRoot(): AccessibilityNodeInfo? {
        val list=windows
        try {
            val apps=list.filter { it.type==AccessibilityWindowInfo.TYPE_APPLICATION }
            val target=apps.firstOrNull { it.isActive } ?: apps.firstOrNull { it.isFocused }
            val root=target?.root ?: rootInActiveWindow ?: return null
            if(root.packageName.isNullOrBlank() || (list.isNotEmpty() && apps.none { it.id==root.windowId }) ||
                (target!=null && target.id!=root.windowId)){
                root.recycle()
                return null
            }
            return root
        } finally { list.forEach { it.recycle() } }
    }

    private fun request(result: CompletableFuture<JSONObject>,action:String,args:JSONObject,attempt:Int=0) {
        if (result.isDone) return
        if(PromptSettings.quiet(this)){
            result.complete(errorResult("quiet_mode").put("retry",false))
            return
        }
        if (active !== this || !ToolBridgeService.running() || !unlocked() || pending != null) {
            result.complete(errorResult("screen_unavailable"))
            return
        }
        val root = applicationRoot()
        val pkg = root?.packageName?.toString()
        val id = root?.windowId
        root?.recycle()
        if (pkg.isNullOrBlank()) {
            if(attempt<7)ui.postDelayed({request(result,action,args,attempt+1)},150)
            else result.complete(errorResult("no_active_window"))
            return
        }
        val reading=action=="read_screen"
        if(!reading && (!DeviceActions.valid(action,args) ||
            pkg != args.optString("package_name"))){
            result.complete(errorResult("unsupported_target"))
            return
        }
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xff122532.toInt())
            setPadding(32, 20, 32, 20)
        }
        panel.addView(TextView(this).apply {
            setTextColor(-1)
            textSize = 16f
            text = if(reading)"Antigravity • Share visible text from $pkg once? It may be sent to the AI model." else "Agy • $action\n"+args.toString(2)
        })
        val actions = LinearLayout(this)
        pending = result
        val expire = Runnable { result.complete(errorResult("approval_timeout")) }
        result.whenComplete { _, _ -> ui.post {
            ui.removeCallbacks(expire)
            if (panel.isAttachedToWindow) wm.removeViewImmediate(panel)
            if (pending === result) pending = null
        } }
        actions.addView(Button(this).apply {
            text = "Deny"
            setOnClickListener { result.complete(errorResult("declined")) }
        })
        actions.addView(Button(this).apply {
            text = if(reading)"Share once" else "Allow once"
            filterTouchesWhenObscured = true
            isEnabled = false
            ui.postDelayed({ isEnabled = true }, 800)
            setOnClickListener {
                if (result.isDone) return@setOnClickListener
                val current = applicationRoot()
                try {
                    if (PromptSettings.quiet(this@AntigravityAccessibilityService) || current == null || !unlocked() || !ToolBridgeService.running() ||
                        current.windowId != id || current.packageName?.toString() != pkg) {
                        result.complete(errorResult("window_changed"))
                    } else result.complete(if(reading)snapshot(current,pkg) else DeviceActions.execute(this@AntigravityAccessibilityService,current,action,args))
                } catch (_: Exception) { result.complete(errorResult("screen_unavailable")) }
                finally { current?.recycle() }
            }
        })
        panel.addView(actions)
        val params = WindowManager.LayoutParams(-1, -2, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP }
        try { wm.addView(panel, params); ui.postDelayed(expire, 20000) }
        catch (_: RuntimeException) { result.complete(errorResult("approval_unavailable")) }
    }

    private fun snapshot(root: AccessibilityNodeInfo, pkg: String): JSONObject {
        val nodes = JSONArray()
        val lines = StringBuilder()
        var remaining = 300
        fun visit(node: AccessibilityNodeInfo, depth: Int) {
            if (--remaining < 0 || depth > 32 || node.isPassword || node.isEditable) return
            if (node.isVisibleToUser) {
                val text = node.text?.take(512)?.toString().orEmpty()
                val desc = node.contentDescription?.take(512)?.toString().orEmpty()
                if (text.isNotBlank() || desc.isNotBlank() || node.isClickable) {
                    nodes.put(JSONObject().put("text", text).put("content_desc", desc)
                        .put("class", node.className?.toString().orEmpty()).put("clickable", node.isClickable))
                    if (text.isNotBlank()) lines.appendLine(text)
                    if (desc.isNotBlank() && desc != text) lines.appendLine(desc)
                }
            }
            for (i in 0 until node.childCount) {
                if (remaining <= 0 || lines.length >= 16000 || i >= 300) break
                val child = node.getChild(i) ?: continue
                try { visit(child, depth + 1) } finally { child.recycle() }
            }
        }
        visit(root, 0)
        return JSONObject().put("package_name", pkg).put("screen_text", lines.toString().trim()).put("nodes", nodes)
    }
}
