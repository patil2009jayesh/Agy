package com.rkjstudio.antigravitymobile

/** One user-started turn. Holds window identity only, never screen content. */
class ScreenTurn(private val pkg:String, private val window:Int, startMs:Long) {
    private val deadline=startMs+60_000L
    private var stopped=false

    fun stop(){ stopped=true }

    fun seconds(now:Long):Int {
        if(now>=deadline)stop()
        return if(stopped)0 else ((deadline-now+999)/1000).toInt()
    }

    fun permits(currentPackage:String?, currentWindow:Int, now:Long, visible:Boolean):Boolean {
        if(!visible || pkg.isBlank() || window<0 || pkg!=currentPackage || window!=currentWindow)stop()
        return seconds(now)>0
    }
}
