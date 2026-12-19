package com.rkjstudio.antigravitymobile

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONObject

object AppIntents {
    private val aliases=mapOf("yt" to "com.google.android.youtube","wa" to "com.whatsapp","whatsapp" to "com.whatsapp","whatsapp business" to "com.whatsapp.w4b",
        "gmail" to "com.google.android.gm","youtube" to "com.google.android.youtube")
    private val command=Regex("""(?i)^(?:open|launch|start|khol) (.{1,80})$|^(.{1,80}?) (?:open kar(?:o| de)?|kholo|khol(?: de)?)$""")
    @JvmStatic fun requestedApp(text:String):String? {
        val m=command.matchEntire(text.trim())?:return null
        return (m.groupValues[1]+m.groupValues[2]).trim()
    }

    fun validDraft(args:JSONObject):Boolean {
        val to=args.opt("recipient") as? String?:return false
        val body=args.opt("body") as? String?:return false
        if(args.length()!=3 || body.isBlank() || body.length>2000 || '\u0000' in body)return false
        return when(args.optString("channel")){
            "whatsapp","whatsapp_business" -> Regex("""\+?[1-9][0-9]{6,14}""").matches(to)
            "email" -> to.length<=254 && Regex("""[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}""").matches(to)
            else -> false
        }
    }

    @JvmStatic fun youtube(context:Context,query:String):JSONObject {
        val url=Uri.parse("https://www.youtube.com/results").buildUpon()
            .appendQueryParameter("search_query",query).build()
        val pkg="com.google.android.youtube"
        val result=start(context,Intent(Intent.ACTION_VIEW,url).setPackage(pkg))
        if(result.optString("error")!="app_unavailable")return result
        val search=start(context,Intent(Intent.ACTION_SEARCH).setPackage(pkg)
            .putExtra(android.app.SearchManager.QUERY,query))
        return if(search.optString("error")=="app_unavailable")start(context,Intent(Intent.ACTION_VIEW,url)) else search
    }

    @JvmStatic fun launch(context:Context,name:String):JSONObject {
        val pm=context.packageManager
        val target=aliases[name.lowercase()]?:name
        val launcher=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val matches=pm.queryIntentActivities(launcher,0).filter {
            it.activityInfo.exported && (it.activityInfo.packageName==target || it.loadLabel(pm).toString().equals(target,true))
        }.distinctBy { it.activityInfo.packageName }
        val info=matches.singleOrNull()?.activityInfo?:return error(if(matches.isEmpty())"app_unavailable" else "ambiguous_app")
        return start(context,Intent.makeMainActivity(android.content.ComponentName(info.packageName,info.name)))
            .put("package_name",info.packageName)
    }

    // Require an explicit UTC offset so a time-zone change cannot silently reinterpret the draft.
    fun eventTimes(args:JSONObject):Pair<Long,Long>? {
        val title=args.opt("title") as? String?:return null
        if(args.length()!=3 || title.isBlank() || title.length>160 || title.any { it.isISOControl() })return null
        return try {
            val start=java.time.OffsetDateTime.parse(args.optString("start")).toInstant().toEpochMilli()
            val end=java.time.OffsetDateTime.parse(args.optString("end")).toInstant().toEpochMilli()
            if(start>=0 && end>start && end-start<=31L*86400000)start to end else null
        }catch(_:java.time.DateTimeException){null}
        catch(_:ArithmeticException){null}
    }

    fun calendar(context:Context,args:JSONObject):JSONObject {
        val (startMs,endMs)=eventTimes(args)?:return error("invalid_event")
        val intent=Intent(Intent.ACTION_INSERT,android.provider.CalendarContract.Events.CONTENT_URI)
            .putExtra(android.provider.CalendarContract.Events.TITLE,args.getString("title"))
            .putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME,startMs)
            .putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME,endMs)
        return start(context,intent).put("saved",false)
    }

    fun compose(context:Context,args:JSONObject):JSONObject {
        if(!validDraft(args))return error("invalid_draft")
        val to=args.getString("recipient")
        val body=args.getString("body")
        val intent=when(args.getString("channel")){
            "email" -> Intent(Intent.ACTION_SENDTO,Uri.parse("mailto:"+Uri.encode(to,"@")+"?body="+Uri.encode(body)))
                .putExtra(Intent.EXTRA_TEXT,body).putExtra(Intent.EXTRA_EMAIL,arrayOf(to))
            else -> Intent(Intent.ACTION_VIEW,Uri.parse("https://wa.me/"+to.removePrefix("+")).buildUpon()
                .appendQueryParameter("text",body).build()).setPackage(if(args.getString("channel")=="whatsapp")"com.whatsapp" else "com.whatsapp.w4b")
        }
        return start(context,intent).put("sent",false)
    }
    private fun error(reason:String)=JSONObject().put("error",reason)
    private fun start(context:Context,intent:Intent):JSONObject {
        if(context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked!=false)return error("locked")
        return try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            JSONObject().put("launch_requested",true)
        }catch(e:android.content.ActivityNotFoundException){error("app_unavailable")}
        catch(e:SecurityException){error("launch_blocked")}
    }
}
