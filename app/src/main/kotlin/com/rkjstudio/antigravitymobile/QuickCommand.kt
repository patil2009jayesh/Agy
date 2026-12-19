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
        private val statusCommand=Regex("""(?i)^(?:(?:use|check|show|tell me) +)?(?:my +)?(?:get_)?(battery|wi-?fi|network|audio|display|time)(?: +(?:status|level|info|bata|batao|check kar))?[?.!]?$""")
        @JvmStatic fun parse(input:String):QuickCommand? {
            val text=input.trim()
            if(text.length !in 4..2200 || text.any{it.isISOControl()})return null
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
