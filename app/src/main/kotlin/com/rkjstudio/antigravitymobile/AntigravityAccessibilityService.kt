package com.rkjstudio.antigravitymobile

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Intent
import android.graphics.PixelFormat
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

// Events are never recorded. Only a local button can trigger traversal.
class AntigravityAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile private var active: AntigravityAccessibilityService? = null
        @JvmStatic fun enabled() = active != null
        fun cancel() { active?.pending?.complete(errorResult("cancelled")) }
        private fun errorResult(code: String) = JSONObject().put("error", code)
        // Called only by the in-app bubble's explicit Send + screen gesture.
        @JvmStatic fun bubbleText(): JSONObject {
            val service=active ?: return errorResult("accessibility_service_disabled")
            if(!service.unlocked())return errorResult("locked")
            val root=service.applicationRoot() ?: return errorResult("no_active_window")
            return try {
                val pkg=root.packageName.toString()
                val text=service.snapshot(root,pkg).getString("screen_text")
                if(text.isBlank())errorResult("no_visible_text")
                else JSONObject().put("package_name",pkg).put("screen_text",text)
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

    private val ui = Handler(Looper.getMainLooper())
    private var pending: CompletableFuture<JSONObject>? = null
    override fun onServiceConnected() { active = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() { cancel() }
    override fun onUnbind(intent: Intent?): Boolean {
        if (active === this) { cancel(); active = null }
        return super.onUnbind(intent)
    }

    private fun unlocked() = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false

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
                    if (current == null || !unlocked() || !ToolBridgeService.running() ||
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
