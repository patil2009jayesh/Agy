package com.rkjstudio.antigravitymobile

/** Parse only user-entered commands, never model replies, files, or screen snapshots. */
data class QuickCommand(val kind:String,val query:String,val body:String="") {
    companion object {
        private const val YT="(?:youtube|yt)"
        private const val WA="(?:whatsapp|wa)"
        private const val OPEN="(?:(?:open|launch) +)?"
        private const val LINK="(?:(?:and|pe|par|mein|me|khol ke|khol kar) +)?"
        private const val SEARCH="(?:search|find)(?: +(?:for|kar|karo))?"
        private val video=listOf(
            Regex("""(?i)^$OPEN$YT +$LINK$SEARCH +(.+)$"""),
            Regex("""(?i)^$SEARCH +(.+?) +(?:on|in) +$YT$"""),
            Regex("""(?i)^$YT +(?:pe|par|mein|me) +(.+?) +search(?: +(?:kar|karo|kar de))?$"""),
            Regex("""(?i)^yt +(.+)$""")
        )
        private val lookup=listOf(
            Regex("""(?i)^$OPEN$WA +$LINK$SEARCH +(.+)$"""),
            Regex("""(?i)^$SEARCH +(.+?) +(?:in|on) +$WA$"""),
            Regex("""(?i)^$WA +(?:pe|par|mein|me) +(.+?) +search(?: +(?:kar|karo|kar de))?$""")
        )
        private val message=listOf(
            Regex("""(?i)^$OPEN$WA +$LINK(?:(?:send +)?(?:msg|message|text) +(?:to +)?)?([^:]+?) *: +(.+)$"""),
            Regex("""(?i)^$WA +(?:pe |par |me |mein )?(.+?) +ko +(.+?) +(?:bhej|bhejo|bhej do|send kar)$"""),
            Regex("""(?i)^$OPEN$WA +$LINK(?:send +)?(?:msg|message|text) +(?:to +)?([^ ]+) +(.+)$"""),
            Regex("""(?i)^wa +([^ ]+) +(.+)$""")
        )
        private val bodyFirst=Regex("""(?i)^(?:send +)?(?:msg|message|text) +(.+) +to +(.+?) +(?:on|via|using) +$WA[.!]?$""")
        private val latest=Regex("""(?i)^(?:(?:go to (?:his|her|their|this|that|the) channel and |(?:yt|youtube) +)?(?:show |list |get )?(?:me )?(?:all )?(?:the )?(?:latest|recent) (?:videos|uploads))(?: +(?:from |of |by |on |for )?(@[a-z0-9_.-]{1,50}|UC[a-z0-9_-]{22}))?[?]?$""")
        private val newFolder=Regex("""(?i)^((?:in +[a-z0-9_-]{1,80} +){0,12})(?:create|make) +(?:a +)?(?:new +)?folder +(?:named +|called +)?([a-z0-9_-]{1,80})(?: +where .+)?$""")
        private const val PHONE_PATH="""(?:downloads?|documents|pictures|music|movies|dcim|/sdcard|/storage/emulated/0)(?:/[a-z0-9_-]+)*"""
        private val into=Regex("""(?i)^(?:create|make) +(?:a +)?(?:new +)?folder +(?:named +|called +)?([a-z0-9_-]{1,80}) +(?:in|inside|under) +($PHONE_PATH)/?[.!]?$""")
        private val hinglish=Regex("""(?i)^($PHONE_PATH)/? +(?:me|mein|mai) +([a-z0-9_-]{1,80}) +(?:naam +(?:ka +)?)?folder +(?:banao|bana|bana do|bana de|create kar|create karo|create kar de)[.!]?$""")
        private val statusCommand=Regex("""(?i)^(?:(?:use|check|show|tell me) +)?(?:my +)?(?:get_)?(battery|wi-?fi|network|audio|display|time)(?: +(?:status|level|info|bata|batao|check kar))?[?.!]?$""")
        @JvmStatic fun parse(input:String):QuickCommand? {
            val text=input.trim()
            if(text.length !in 4..2200 || text.any{it.isISOControl()})return null
            if(text.startsWith("project mkdir ",true))return QuickCommand("project_mkdir",text.substring(14).trim())
            into.matchEntire(text)?.let {return QuickCommand("project_mkdir",it.groupValues[1],it.groupValues[2])}
            hinglish.matchEntire(text)?.let {return QuickCommand("project_mkdir",it.groupValues[2],it.groupValues[1])}
            newFolder.matchEntire(text)?.let {
                val parent=it.groupValues[1].trim().split(Regex(" +")).filterIndexed { i,_ -> i%2==1 }
                    .joinToString("/").replaceFirst(Regex("(?i)^downloads?(?=/|$)"),"Download")
                return QuickCommand("project_mkdir",it.groupValues[2],parent)
            }
            for(prefix in listOf("gh cat ","gh ls ","project cat ","project ls ")){
                if(text.startsWith(prefix,true)){
                    val kind=if(prefix.startsWith("gh"))"github_read" else if(prefix=="project cat ")"project_read" else "project_list"
                    return QuickCommand(kind,text.substring(prefix.length).trim())
                }
            }
            when(text.lowercase()){
                "gh auth status","github status" -> return QuickCommand("github_status","")
                "gh repo view" -> return QuickCommand("github_repo","")
                "gh issue list" -> return QuickCommand("github_activity","issues")
                "gh pr list" -> return QuickCommand("github_activity","pulls")
                "gh log" -> return QuickCommand("github_activity","commits")
                "gh ls" -> return QuickCommand("github_read","")
                "project status","storage status" -> return QuickCommand("project_status","")
                "project ls" -> return QuickCommand("project_list","")
            }
            bodyFirst.matchEntire(text)?.let {
                val body=it.groupValues[1].trim()
                val name=it.groupValues[2].trim()
                if(name.length in 1..80 && body.length in 1..2000)return QuickCommand("whatsapp",name,body)
            }
            latest.matchEntire(text)?.let { return QuickCommand("uploads",it.groupValues[1]) }
            statusCommand.matchEntire(text)?.let {
                return QuickCommand("status",it.groupValues[1].lowercase().replace("-",""))
            }
            for(pattern in video){
                val query=pattern.matchEntire(text)?.groupValues?.get(1)?.trim()?:continue
                if(query.length !in 1..250 || query.lowercase() in setOf("kholo","open karo","open kar","khol","khol de","search"))return null
                return QuickCommand("youtube",query)
            }
            for(pattern in lookup){
                val name=pattern.matchEntire(text)?.groupValues?.get(1)?.trim()?:continue
                return if(name.length in 1..80)QuickCommand("whatsapp",name) else null
            }
            for(pattern in message){
                val match=pattern.matchEntire(text)?:continue
                val name=match.groupValues[1].trim()
                val body=match.groupValues[2].trim()
                if(name.length !in 1..80 || body.length !in 1..2000 || name.lowercase() in
                    setOf("open","khol","business","pe","par","me","mein","and","search","msg","message"))return null
                return QuickCommand("whatsapp",name,body)
            }
            return null
        }
        @JvmStatic fun matchesName(label:String,query:String):Boolean {
            val words=label.trim().lowercase().split(Regex("""\s+"""))
            val wanted=query.trim().lowercase().split(Regex("""\s+"""))
            return wanted.all { part -> part.isNotBlank() && words.any { it.startsWith(part) } }
        }
    }
}
