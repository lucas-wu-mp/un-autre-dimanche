package studio.dimanche.returning

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log
import java.io.Closeable

internal class Riversong(ctx:Context):Closeable{
    private val bank=SoundPool.Builder().setMaxStreams(7).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    ).build()
    private val ids=mutableMapOf<String,Int>()
    private var bed=0;private var live=false;private var ready=false;private var closed=false
    init{
        bank.setOnLoadCompleteListener{_,id,status->
            if(!closed&&id==ids["river"]&&status==0){ready=true;enabled(live)}
        }
        for(n in listOf("river","enter","shutter","voice","switch","row","orb","wing","paper","meet","wind")){
            try {ids[n]=ctx.assets.openFd("music/$n.wav").use{bank.load(it,1)}}
            catch(e:Exception){Log.w(LOG,"Sound $n unavailable",e)}
        }
    }
    fun enabled(on:Boolean){
        if(closed)return
        live=on
        if(!on){bank.autoPause();return}
        bank.autoResume()
        if(ready&&bed==0)bed=bank.play(ids.getValue("river"),.51f,.51f,3,-1,1f)
    }
    fun cue(what:String){
        if(closed||!live)return
        val id=ids[what]?:return
        val level=when(what){"row"->.41f;"orb"->.43f;"shutter"->.83f;else->.48f}
        bank.play(id,level,level,2,0,1f)
    }
    override fun close(){if(closed)return;closed=true;bank.setOnLoadCompleteListener(null);bank.release()}
}
