package com.rkjstudio.antigravitymobile

import android.content.Context
import org.json.JSONArray

object PromptSettings {
    @JvmStatic fun quiet(app:Context)=app.getSharedPreferences("agent_ui",Context.MODE_PRIVATE)
        .getBoolean("quiet",true)

    @JvmStatic fun setQuiet(app:Context,value:Boolean){
        app.getSharedPreferences("agent_ui",Context.MODE_PRIVATE).edit().putBoolean("quiet",value).apply()
        if(value)AntigravityAccessibilityService.dismissPending()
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
