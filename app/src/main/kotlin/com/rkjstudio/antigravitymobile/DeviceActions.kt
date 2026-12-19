package com.rkjstudio.antigravitymobile

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo as Node
import org.json.JSONObject

object DeviceActions {
    val allowed=setOf("com.google.android.youtube","com.google.android.keep","com.google.android.calculator",
        "com.android.calculator2","com.coloros.calculator","com.oppo.calculator","com.coloros.note")
    val fields=mapOf("open_app" to "","click_node" to "label","type_text" to "text",
        "swipe" to "direction","go_back" to "","go_home" to "")
    fun valid(name:String,args:JSONObject):Boolean{
        val key=fields[name]?:return false
        if(args.optString("package_name") !in allowed)return false
        if(key.isEmpty())return args.length()==1
        val value=args.opt(key) as? String?:return false
        return args.length()==2 && value.isNotBlank() && value.length<=100 &&
            !Regex("[\\p{Cc}\\p{Cf}]").containsMatchIn(value) &&
            (key!="direction"||value in setOf("up","down"))
    }
    fun execute(service:AccessibilityService,root:Node,name:String,args:JSONObject):JSONObject{
        val pkg=args.getString("package_name")
        fun fail(reason:String)=JSONObject().put("error",reason)
        if(!valid(name,args))return fail("invalid_action")
        if(name=="open_app"){
            if(root.packageName?.toString()!=service.packageName)return fail("open_from_agy_only")
            val launch=service.packageManager.getLaunchIntentForPackage(pkg)?:return fail("app_unavailable")
            service.startActivity(launch)
            return JSONObject().put("launched",pkg)
        }
        if(root.packageName?.toString()!=pkg)return fail("wrong_app")
        val hits=mutableListOf<Node>()
        var limit=300
        var blocked=false
        val sensitive=Regex("(?i)password|verification code|payment|purchase|sign in|credit card|one.time code")
        fun walk(n:Node,depth:Int){
            if(--limit<0||depth>30||n.isPassword){blocked=true;return}
            if(n.isVisibleToUser&&n.isEnabled&&n.packageName?.toString()==pkg){
                val labels=listOfNotNull(n.text?.toString(),n.contentDescription?.toString())
                if(labels.any{sensitive.containsMatchIn(it)})blocked=true
                val match=when(name){
                    "click_node" -> n.isClickable&&!n.isEditable&&args.optString("label") in labels
                    "type_text" -> n.isEditable&&n.isFocused&&(n.text.isNullOrEmpty()||n.isShowingHintText)
                    "swipe" -> n.isScrollable&&hits.isEmpty()
                    else -> false
                }
                if(match)hits.add(Node.obtain(n))
            }
            for(i in 0 until n.childCount){
                if(blocked||i>=300){blocked=true;break}
                val child=n.getChild(i)?:continue
                try{walk(child,depth+1)}finally{child.recycle()}
            }
        }
        try{
            walk(root,0)
            if(blocked)return fail("sensitive_or_complex_screen")
            val ok=when(name){
                "go_home" -> service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                "go_back" -> service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                else -> {
                    val target=hits.singleOrNull()?:return fail("no_unique_target")
                    when(name){
                        "click_node" -> target.performAction(Node.ACTION_CLICK)
                        "type_text" -> target.performAction(Node.ACTION_SET_TEXT,Bundle().apply{
                            putCharSequence(Node.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,args.getString("text"))
                        })
                        else -> target.performAction(if(args.getString("direction")=="up")Node.ACTION_SCROLL_FORWARD else Node.ACTION_SCROLL_BACKWARD)
                    }
                }
            }
            return if(ok)JSONObject().put("performed",name) else fail("action_unavailable")
        }finally{hits.forEach{it.recycle()}}
    }
}
