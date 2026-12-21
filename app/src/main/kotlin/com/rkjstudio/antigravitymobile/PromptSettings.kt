package com.rkjstudio.antigravitymobile

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object PromptSettings {
    @JvmStatic fun inlineReview(app:Context)=app.getSharedPreferences("agent_ui",Context.MODE_PRIVATE)
        .getBoolean("inline_review",true)

    // Only a user tap can select an engine-supplied remembered read option.
    // Never infer approval scope from the display title or synthesize option IDs.
    @JvmStatic fun rememberRead(tool:JSONObject?,options:JSONArray?):JSONObject? {
        if (tool?.optString("kind")!="read" || options==null || decline(options)==null) return null
        var found:JSONObject?=null
        for (i in 0 until options.length()) {
            val option=options.optJSONObject(i)?:return null
            if(option.optString("kind")!="allow_always")continue
            val label=option.opt("name") as? String?:return null
            if(found!=null || label.isBlank() || label.length>160 || label.any { it.isISOControl() })return null
            found=option
        }
        return found
    }

    // A missing or ambiguous rejection option cancels the request.
    @JvmStatic fun decline(options:JSONArray?):String? {
        if(options==null)return null
        val ids=HashSet<String>()
        var reject:String?=null
        for(i in 0 until options.length()){
            val option=options.optJSONObject(i)?:return null
            val id=option.opt("optionId") as? String?:return null
            if(id.isBlank() || !ids.add(id))return null
            if(option.optString("kind")=="reject_once")reject=id
        }
        return reject
    }
}
