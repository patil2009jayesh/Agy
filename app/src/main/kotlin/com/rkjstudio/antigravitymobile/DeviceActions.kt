package com.rkjstudio.antigravitymobile

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo as Node
import org.json.JSONObject

object DeviceActions {
    val allowed=setOf("com.google.android.youtube","com.google.android.keep","com.google.android.calculator",
        "com.android.calculator2","com.coloros.calculator","com.oppo.calculator","com.coloros.note","com.whatsapp","com.whatsapp.w4b","com.google.android.gm")
    val fields=mapOf("click_node" to "label","type_text" to "text",
        "swipe" to "direction","go_back" to "","go_home" to "")
    fun valid(name:String,args:JSONObject):Boolean{
        val key=fields[name]?:return false
        if(args.optString("package_name") !in allowed)return false
        if(key.isEmpty())return args.length()==1
        val value=args.opt(key) as? String?:return false
        return args.length()==2 && value.isNotBlank() && value.length<=100 &&
            !Regex("[\\p{Cc}\\p{Cf}]").containsMatchIn(value) &&
            (key!="direction"||value in setOf("up","down","left","right"))
    }
    private fun scrollId(args:JSONObject)=when(args.optString("direction")){
        "left" -> Node.AccessibilityAction.ACTION_SCROLL_RIGHT.id
        "right" -> Node.AccessibilityAction.ACTION_SCROLL_LEFT.id
        "up" -> Node.ACTION_SCROLL_FORWARD
        else -> Node.ACTION_SCROLL_BACKWARD
    }
    private val searchLabels=setOf("search","ask meta ai or search","search youtube","search…","search...")
    fun isSearch(pkg:String,label:String)=pkg in setOf("com.whatsapp","com.whatsapp.w4b","com.google.android.youtube") &&
        label.trim().lowercase() in searchLabels

    fun execute(service:AccessibilityService,root:Node,name:String,args:JSONObject):JSONObject{
        val pkg=args.getString("package_name")
        fun fail(reason:String)=JSONObject().put("error",reason)
        if(!valid(name,args))return fail("invalid_action")
        if(root.packageName?.toString()!=pkg)return fail("wrong_app")
        val hits=mutableListOf<Node>()
        // Only an exact search control may ignore unrelated payment menu labels.
        val search=name=="click_node" && isSearch(pkg,args.optString("label"))
        val budget=if(search)900 else 300
        var limit=budget
        var blocked=false
        val sensitive=Regex("(?i)password|verification code|payment|purchase|sign in|credit card|one.time code")
        fun walk(n:Node,depth:Int,parent:Node?=null,restricted:Boolean=false){
            val clickable=if(n.isClickable && n.isEnabled && n.isVisibleToUser && !n.isEditable && n.packageName?.toString()==pkg)n else parent
            if(--limit<0||depth>30||n.isPassword){blocked=true;return}
            var unsafe=restricted
            if(n.isVisibleToUser&&n.isEnabled&&n.packageName?.toString()==pkg){
                val labels=listOfNotNull(n.text?.toString(),n.contentDescription?.toString())
                if(labels.any{sensitive.containsMatchIn(it)}){
                    if(!search){blocked=true;return}
                    unsafe=true
                }
                if(search && clickable!=null && (clickable.isPassword||clickable.isEditable))unsafe=true
                val match=when(name){
                    "click_node" -> if(search) !unsafe && (clickable!=null || (n.isEditable&&n.isClickable)) &&
                        labels.any { isSearch(pkg,it) } else clickable!=null&&!n.isEditable&&args.optString("label") in labels
                    "type_text" -> n.isEditable&&n.isFocused&&(n.text.isNullOrEmpty()||n.isShowingHintText)
                    "swipe" -> hits.isEmpty() && n.actionList.any { it.id==scrollId(args) }
                    else -> false
                }
                if(match){
                    val hit=if(name=="click_node"&&!n.isEditable)clickable!! else n
                    if(hit !in hits)hits.add(Node.obtain(hit))
                }
            }
            for(i in 0 until n.childCount){
                if(blocked||i>=budget){blocked=true;break}
                val child=n.getChild(i)?:continue
                try{walk(child,depth+1,clickable,unsafe)}finally{child.recycle()}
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
                        else -> target.performAction(scrollId(args))
                    }
                }
            }
            return if(ok)JSONObject().put("performed",name) else fail("action_unavailable")
        }finally{hits.forEach{it.recycle()}}
    }
}
