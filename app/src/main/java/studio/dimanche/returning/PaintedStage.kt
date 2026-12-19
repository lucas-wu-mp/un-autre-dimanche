package studio.dimanche.returning

import android.util.Log
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.toMeters
import kotlinx.coroutines.*
import kotlin.math.*

private const val PAD="pad"
private const val END="end"
private const val LENS="lens"
private const val PANEL=1240
private data class Label(
    val moment:Moment,val paused:Boolean,val caption:String,val hint:Hint,val score:Int,
    val mode:Travel,val possible:String,val go:String,val air:Boolean,val first:Boolean,
    val slow:Boolean,val fast:Boolean,val guided:Boolean,val zoom:Int,val after:Boolean,val boarding:Boolean
)
private fun label(r:Riverside):Label{
    val q=r.q
    return Label(q.moment,q.paused,q.caption,q.hint(),q.score,q.mode,q.context,q.goText,
        q.flying,q.closeView,q.slow,q.fast,q.guided,(39*q.zoom).roundToInt(),q.timer>=2.6f,q.atDock||q.nearEcho)
}
@Composable private fun Bar(content:@Composable RowScope.()->Unit){
    Row(horizontalArrangement=Arrangement.spacedBy(18.dp),
        verticalAlignment=Alignment.CenterVertically,content=content)
}
@Composable private fun Paddle(action:(Act)->Unit,stroke:(Int,Float)->Unit){
    var dist by remember{mutableFloatStateOf(0f)}
    var steer by remember{mutableFloatStateOf(0f)}
    val latest by rememberUpdatedState(stroke)
    val surface=Modifier.pointerInput(Unit){
        detectDragGestures(
            onDragStart={dist=0f;steer=0f},
            onDragCancel={dist=0f;steer=0f},
            onDragEnd={
                if(dist>.115f){
                    val side=when{steer<-.32f->-1;steer>.32f->1;else->0}
                    latest(side,.61f+dist*.61f)
                }
                dist=0f;steer=0f
            }
        ){change,a->
            change.consume()
            dist=(dist+a.y/size.height).coerceIn(0f,1.4f)
            steer+=a.x/size.width
        }
    }
    Choice(if(dist>.115f)"松手" else "划桨 ↓",126,28,false,surface){action(Act.OARS)}
}
@Composable private fun Deck(
    l:Label?,diary:Diary,action:(Act)->Unit,stroke:(Int,Float)->Unit
){
    Box(Modifier.size(PANEL.dp,273.dp),contentAlignment=Alignment.BottomCenter){
        if(l==null){Line("风吹过了树梢。",33);return@Box}
        if(l.moment==Moment.DEVELOP)return@Box
        Column(Modifier.background(Color(0xe0152a26),frameShape).padding(24.dp,15.dp),
          horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(14.dp)){
            when{
                l.paused->{
                    Line("加速片刻，便能飞奔。想慢下来，点「常速」。",28,brass)
                    Bar{
                        Choice("继续",145,31,true){action(Act.RESUME)}
                        Choice(if(l.first)"看见自己" else "第一人称",174,28){action(Act.VIEW)}
                        Choice(if(l.slow)"普通速度" else "慢一点",179,28){action(Act.SLOW)}
                        Choice(if(diary.muted)"开声音" else "静音",135,29){action(Act.MUTE)}
                        Choice("回栈桥",145,29){action(Act.RECALL)}
                        Choice("回展厅",145,29){action(Act.HOME)}
                    }
                    Bar{
                        Choice("退一步",166,28){action(Act.RESUME);action(Act.BACK)}
                        Choice("转身",150,28){action(Act.RESUME);action(Act.DIRECTION)}
                        Choice("沿河前行",201,28){action(Act.RESUME);action(Act.STEER)}
                        if(l.air){
                            Choice("升高",136,28){action(Act.ALT_UP)}
                            Choice("降低",136,28){action(Act.ALT_DOWN)}
                        }
                    }
                }
                l.moment==Moment.OFFER->{
                    Line("“打扰一下。能替我拍张照吗？”",37)
                    Bar{
                        Choice("接过相机",238,32,true){action(Act.ACCEPT)}
                        Choice("再走一会儿",253,31){action(Act.DECLINE)}
                    }
                }
                l.moment==Moment.CAMERA->{
                    Line("拖动取景框。等他站好了，再按快门。　${l.zoom} mm",28,ivory)
                    Bar{
                        Choice("远一点",155,28){action(Act.WIDER)}
                        Choice("近一点",155,28){action(Act.CLOSER)}
                        Choice("按下快门",212,32,true){action(Act.SHUTTER)}
                        Choice("重新取景",190,28){action(Act.RESET)}
                        Choice("放下相机",190,28){action(Act.DECLINE)}
                    }
                }
                l.moment==Moment.PRINTS->Bar{
                    Choice("再陪他一会儿",286,32,true){action(Act.STAY)}
                    Choice("回到展厅",212,32){action(Act.HOME)}
                }
                else->{
                    val d=if(l.hint.distance==0)"" else "  ${l.hint.distance} m"
                    Bar{
                        Line("☀  ${l.score}",30,brass)
                        if(l.caption.isNotEmpty())Line(l.caption,29)
                        else Line(l.hint.bearing+"   "+l.hint.text+d,30)
                    }
                    Row(horizontalArrangement=Arrangement.spacedBy(13.dp),
                      verticalAlignment=Alignment.CenterVertically){
                        Choice("左转",103,28){action(Act.LEFT)}
                        Choice(l.go,132,29,!l.boarding){action(Act.GO)}
                        Choice("右转",103,28){action(Act.RIGHT)}
                        Choice(if(l.fast)"常速" else "加速",106,28,l.fast){action(Act.BOOST)}
                        if(!l.air){
                            if(l.mode!=Travel.BOAT)
                                Choice(if(l.mode==Travel.WALK)"骑车" else "下车",117,28){action(Act.BIKE)}
                            else Paddle(action,stroke)
                        }else Choice("升高",117,28){action(Act.ALT_UP)}
                        Choice(if(l.air)"收翼" else "展翼",106,28){action(Act.WINGS)}
                        Choice(l.possible,136,28,l.boarding){action(Act.USE)}
                        Choice(if(l.first)"跟拍" else "第一人称",152,27){action(Act.VIEW)}
                        Choice("暂停",105,28){action(Act.STOP)}
                    }
                }
            }
        }
    }
}
@Composable private fun Frame(adjust:(Float,Float)->Unit){
    val now by rememberUpdatedState(adjust)
    Box(Modifier.size(1120.dp,776.dp).background(Color(0x050b160c)).border(3.dp,Color(0xc4fff5d8))
        .pointerInput(Unit){
            detectDragGestures(onDragEnd={Log.i(LOG,"Reframed")}){change,d->change.consume();now(4.35f*d.x/size.width,-3.1f*d.y/size.height)}
        },contentAlignment=Alignment.Center){
        Box(Modifier.size(69.dp,56.dp).border(2.dp,Color(0xb2fff5d8)))
    }
}
@Composable internal fun PaintedStage(diary:Diary){
    val nav=LocalSpatialNavigator.current
    val context=androidx.compose.ui.platform.LocalContext.current
    val tasks=rememberCoroutineScope()
    val active=activeScene()
    val current by rememberUpdatedState(active)
    val sound=remember{Riversong(context)}
    var closing by remember{mutableStateOf(false)}
    var gone by remember{mutableStateOf(false)}
    var river by remember{mutableStateOf<Riverside?>(null)}
    var board by remember{mutableStateOf<Label?>(null)}
    var controls by remember{mutableStateOf<Entity?>(null)}
    var print by remember{mutableStateOf<Entity?>(null)}
    var lens by remember{mutableStateOf<Entity?>(null)}
    val padScale=1.66f/PANEL.dp.toMeters
    val printScale=1.58f/1120.dp.toMeters
    val lensScale=1.82f/1120.dp.toMeters
    fun restore(){
        runCatching{nav.restoreWindowContainer(HALL)}
        if(diary.loupeOpen)runCatching{nav.restoreWindowContainer(LOUPE,LEAF)}
        if(diary.printsOpen)runCatching{nav.restoreWindowContainer(ALBUM,LEAF)}
    }
    fun leave(){
        if(closing||gone)return
        closing=true
        river?.q?.let{it.clearMotion();diary.save(it)}
        restore()
        tasks.launch{
            try{nav.closeStage()}
            catch(e:CancellationException){throw e}
            catch(e:Exception){closing=false;Log.e(LOG,"Close stage",e)}
        }
    }
    fun refresh(set:Riverside){
        val q=set.q;val last=board
        val next=label(set)
        if(last==next)return
        if(last?.moment!=next.moment||last.paused!=next.paused||last.first!=next.first||last.mode!=next.mode){
            val final=q.moment==Moment.PRINTS
            print?.enabled=final;lens?.enabled=q.moment==Moment.CAMERA
            val y=when{
                q.paused->1.58f
                final->.975f
                q.moment==Moment.CAMERA->.889f
                q.moment==Moment.OFFER->1.01f
                else->.879f
            }
            // Keep the controls in front of the gunwales in first person.
            // Project from the reference eye so buttons retain their angular size.
            val depth=if(!q.paused&&q.moment==Moment.BANK&&q.closeView&&q.mode!=Travel.WALK).56f else 1f
            controls?.size(padScale*depth)?.at(0f,1.795f+(y-1.795f)*depth,-1.617f*depth)
                ?.look(0f,if(q.paused)0f else -.205f)
            Log.i(LOG,"View ${q.moment}, pause=${q.paused}, found=${q.count}, score=${q.score}")
        }
        board=next
    }
    fun handle(a:Act){
        if(closing||gone||!current)return
        if(a==Act.HOME){leave();return}
        val set=river?:return
        if(!set.arrived)return
        if(a==Act.MUTE)diary.mute()else set.q.act(a)
        set.sync();refresh(set);diary.save(set.q)
        val q=set.q
        Log.i(LOG,"Tap $a -> ${q.moment} ${q.mode} (${q.x},${q.z}) cruising=${q.cruising} air=${q.flying} points=${q.score} fast=${q.fast} eyes=${q.closeView}")
    }
    DisposableEffect(Unit){
        diary.inside=true;diary.preparing=false
        onDispose{
            gone=true
            river?.let{diary.save(it.q);it.close()};river=null
            diary.arriving?.close();diary.arriving=null
            sound.close()
            diary.inside=false;diary.preparing=false
            restore();Log.i(LOG,"Stage closed")
        }
    }
    LaunchedEffect(active,closing,diary.muted){sound.enabled(active&&!closing&&!diary.muted)}
    LaunchedEffect(active,river,closing){
        val set=river?:return@LaunchedEffect
        if(!active||closing){set.q.suspend();diary.save(set.q);refresh(set);return@LaunchedEffect}
        var last=withFrameNanos{it}
        var stored=last;var ledger=last;var update=last;var frames=0
        var intro=set.arrived
        try{
            while(isActive&&current&&!gone&&!closing&&river===set){
                val now=withFrameNanos{it}
                val dt=(now-last).coerceIn(0,90_000_000L)*1e-9f
                last=now;frames++
                set.update(dt)
                if(!intro&&set.arrived){controls?.enabled=true;sound.cue("enter");intro=true}
                if(now-update>125000000L){refresh(set);update=now}
                if(now-stored>1600000000L){diary.save(set.q);stored=now}
                if(now-ledger>15_000_000_000L){
                    val q=set.q
                    Log.i(LOG,"Loop ${q.moment} ${q.mode} x=${q.x} z=${q.z} sun=${q.count} score=${q.score} frames=$frames span=${(now-ledger)/1000000L} ms paused=${q.paused} speed=${q.speed} boost=${q.fast} surge=${q.surge} cadence=${q.cadence}")
                    frames=0;ledger=now
                }
            }
        }catch(e:CancellationException){throw e}
         catch(e:Exception){diary.error="漫游已暂停。可以接着上次走。";Log.e(LOG,"Loop stopped",e);leave()}
    }
    SpatialView(modifier=Modifier.fillMaxSize(),attachments={
        AttachmentPanel(id=PAD){
            Deck(board,diary,::handle){side,strength->
                if(current&&!gone&&!closing){
                    river?.q?.row(side,strength)
                    Log.i(LOG,"Paddle drag side=$side strength=$strength")
                }
            }
        }
        AttachmentPanel(id=END){Prints(board?.after==true,true)}
        AttachmentPanel(id=LENS){ Frame{dx,dy->if(current&&!gone&&!closing)river?.q?.adjust(dx,dy)} }
    },initial={content,attachments->
        val reserve=diary.arriving;diary.arriving=null
        val kit=reserve?:Repertoire()
        try{
            if(reserve==null)withContext(Dispatchers.IO){kit.load(context.assets)}
            currentCoroutineContext().ensureActive()
            if(closing||gone){kit.close();return@SpatialView}
            val q=Journey(kit.map){sound.cue(it)}
            if(!diary.fresh)q.restore(diary.state)
            val mounted=Riverside(kit,q)
            content.addEntity(mounted.root)
            val p=checkNotNull(attachments.entity(PAD)).size(padScale)
            val e=checkNotNull(attachments.entity(END)).at(0f,1.709f,-1.78f).size(printScale)
            val f=checkNotNull(attachments.entity(LENS)).at(0f,1.56f,-1.89f).size(lensScale)
            p.enabled=mounted.arrived;e.enabled=false;f.enabled=false
            content.addEntity(p);content.addEntity(e);content.addEntity(f)
            controls=p;print=e;lens=f
            refresh(mounted);river=mounted
            diary.fresh=false;diary.save(q)
            runCatching{nav.minimizeWindowContainer(HALL)}
            if(diary.loupeOpen)runCatching{nav.minimizeWindowContainer(LOUPE,LEAF)}
            if(diary.printsOpen)runCatching{nav.minimizeWindowContainer(ALBUM,LEAF)}
            Log.i(LOG,"Full attached / controls scale=$padScale / game=${q.moment}")
        }catch(e:CancellationException){kit.close();throw e}
         catch(e:Exception){kit.close();diary.error="画里的景物未能展开，请重试。";Log.e(LOG,"Stage setup",e);leave()}
    })
}
