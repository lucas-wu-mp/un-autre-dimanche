package studio.dimanche.returning

import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.util.Log
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.pico.spatial.core.platform.SpatialBuild
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.pico.spatial.ui.foundation.hover.spatialHoverEffectGroup
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.platform.containers.*
import kotlinx.coroutines.*
import kotlin.math.*

internal val ivory=Color(0xfff7ecd1)
internal val brass=Color(0xffeac07d)
internal val green=Color(0xff152a26)
internal val paper=Color(0xfffaf1d9)
internal val textFamily=FontFamily(Font(R.font.dimanche))
internal val frameShape=RoundedCornerShape(19.dp)

@Composable internal fun Line(s:String,n:Int=30,c:Color=ivory,space:Float=.5f,latin:Boolean=false){
    BasicText(s,maxLines=1,overflow=TextOverflow.Ellipsis,style=TextStyle(color=c,fontSize=n.sp,
        fontFamily=if(latin)FontFamily.Serif else textFamily,letterSpacing=space.sp))
}
@Composable internal fun Choice(s:String,w:Int=187,n:Int=30,focus:Boolean=false,
                               modifier:Modifier=Modifier,click:()->Unit){
    val source=remember{MutableInteractionSource()}
    val hover by source.collectIsHoveredAsState()
    val down by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val active=hover||focused||down
    val shape=RoundedCornerShape(9.dp)
    val warm=Color(0xffffe3a5)
    val bg=when{down->brass;active->warm;focus->Color(0xff304e41);else->Color(0xda1b302c)}
    Box(modifier.width(w.dp).height(76.dp).clip(shape).background(bg)
        .border(if(focus)2.dp else 1.dp,if(active||focus)brass else Color(0x8cd7bd86),shape)
        .spatialHoverEffectGroup()
        .clickable(interactionSource=source,indication=null,role=Role.Button,onClick=click),
        contentAlignment=Alignment.Center){
        Line(s,n,if(active)green else ivory,1.35f)
        // System-rendered hover. No gaze coordinates enter application state.
        // Mouse, keyboard focus and press feedback use the interaction source.
        if(SpatialBuild.isSpatialPlatform()&&!active){
            Box(Modifier.matchParentSize().clearAndSetSemantics{}
                .spatialHoverEffect { state -> alpha(if(state.isActive)1f else 0f) }
                .background(warm,shape).border(2.dp,brass,shape),
                contentAlignment=Alignment.Center){
                Line(s,n,green,1.35f)
            }
        }
    }
}
@Composable private fun imageFile(path:String,level:Int=1):ImageBitmap?{
    val context=LocalContext.current
    val image by produceState<ImageBitmap?>(null,path,level){
        value=withContext(Dispatchers.IO){
            context.assets.open(path).use{
                checkNotNull(BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{
                    inScaled=false;inSampleSize=level
                })).asImageBitmap()
            }
        }
    }
    return image
}
@Composable internal fun Plate(path:String,label:String,mod:Modifier,level:Int=1,crop:Boolean=false){
    val image=imageFile(path,level)
    if(image!=null)Image(image,label,mod,contentScale=if(crop)ContentScale.Crop else ContentScale.FillBounds)
}

@Composable internal fun Gallery(book:Diary){
    val nav=LocalSpatialNavigator.current
    val tasks=rememberCoroutineScope()
    val context=LocalContext.current
    val active=activeScene()
    val busy=book.inside||book.preparing
    var details by remember{mutableStateOf(false)}
    fun walk(fresh:Boolean){
        if(book.preparing||book.inside||!active)return
        book.preparing=true;book.fresh=fresh;book.error=""
        tasks.launch{
            val set=Repertoire()
            var transferred=false
            try{
                withContext(Dispatchers.IO){set.load(context.assets)}
                currentCoroutineContext().ensureActive()
                book.arriving=set
                when(val result=nav.openStage(ISLE,StageStyle.Full)){
                    OpenStageResult.Allowed->{transferred=true;Log.i(LOG,"Stage allowed / Full")}
                    OpenStageResult.NotAllowed->book.error="请先关闭其他沉浸应用。"
                    is OpenStageResult.Error->book.error="暂时无法入画  "+result.code
                }
            }catch(e:CancellationException){throw e}
             catch(e:Exception){book.error="画中景物未能载入，请重试。";Log.e(LOG,"Gallery",e)}
            finally{
                if(!transferred&&book.arriving===set){book.arriving=null;set.close()}
                else if(!transferred&&!book.inside)set.close()
                if(!transferred)book.preparing=false
            }
        }
    }
    fun open(id:String,shown:Boolean){
        if(busy)return
        runCatching{
            if(!shown||!nav.restoreWindowContainer(id,LEAF))nav.openWindowContainer(id,LEAF)
        }.onFailure{book.error="请先关闭一个空间窗口。"}
        Log.i(LOG,"Gallery window $id")
    }
    Box(Modifier.fillMaxSize().clip(frameShape).background(green),contentAlignment=Alignment.Center){
        Plate("studio-bg.jpg","临窗的书房",Modifier.fillMaxSize(),crop=true)
        Box(Modifier.fillMaxSize().background(Color(0x23172a27)))
        Column(Modifier.fillMaxSize().padding(42.dp,24.dp),horizontalAlignment=Alignment.CenterHorizontally,
            verticalArrangement=Arrangement.SpaceBetween){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                Column{
                    Line("又一个星期日",48,ivory,6f)
                    Line("UN AUTRE DIMANCHE",19,ivory,5.2f,true)
                }
                Row(horizontalArrangement=Arrangement.spacedBy(16.dp)){
                    if(book.seen)Choice("旧相簿",148,28){open(ALBUM,book.printsOpen)}
                    Choice(if(details)"收起展签" else "作品展签",169,27){details=!details}
                    Choice(if(book.muted)"开启声音" else "关闭声音",169,27){book.mute()}
                }
            }
            Box(Modifier.size(1006.dp,676.dp).clickable(enabled=!busy,role=Role.Button){open(LOUPE,book.loupeOpen)},contentAlignment=Alignment.Center){
                Box(Modifier.size(976.dp,646.dp).clip(RoundedCornerShape(2.dp)),contentAlignment=Alignment.Center){Plate("gilt.jpg","金色画框",Modifier.requiredSize(1006.dp,676.dp))}
                Plate("preview.jpg","乔治·修拉，大碗岛的星期天下午",Modifier.size(898.dp,598.dp))
                if(details){
                    Column(Modifier.background(Color(0xf5f5e9d0)).padding(36.dp,29.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
                        Line("乔治·修拉　1859—1891",32,green)
                        Line("《大碗岛的星期天下午》",43,green)
                        Line("A Sunday on La Grande Jatte — 1884",30,green,1.5f,true)
                        Line("1884—1886　布面油画　芝加哥艺术博物馆藏",26,green)
                        Line("馆藏编号 1926.224　图源 Wikimedia Commons",24,green)
                    }
                }
            }
            Row(horizontalArrangement=Arrangement.spacedBy(24.dp)){
                if(!busy){
                    Choice(if(book.state==null)"走进画里  →" else "接着上次走",247,32,true){walk(book.state==null)}
                    Choice("细看原画",206,31){open(LOUPE,book.loupeOpen)}
                    if(book.state!=null)Choice("从头漫游",206,31){walk(true)}
                }else Line(if(book.inside)"河面上起风了。" else "树影动了，远处有水声。",31)
            }
            Line(book.error.ifEmpty{"画上是星期日。第一次见它的那天，却是个星期一。"},25,ivory,1.3f)
        }
    }
}

/** Zoom the genuine 7680 x 5112 image. Decode only a bounded rectangle;
 * the plate shown in the room never substitutes for this region. */
@Composable internal fun Study(book:Diary){
    val context=LocalContext.current;val nav=LocalSpatialNavigator.current
    var zoom by remember{mutableFloatStateOf(1f)}
    var x by remember{mutableFloatStateOf(.5f)};var y by remember{mutableFloatStateOf(.5f)}
    var image by remember{mutableStateOf<ImageBitmap?>(null)}
    var fail by remember{mutableStateOf(false)}
    var ready by remember{mutableStateOf(false)}
    DisposableEffect(Unit){book.loupeOpen=true;onDispose{book.loupeOpen=false}}
    fun slide(dx:Float,dy:Float){
        val edge=.5f/zoom
        x=(x+dx).coerceIn(edge,1f-edge);y=(y+dy).coerceIn(edge,1f-edge)
    }
    fun change(f:Float){zoom=(zoom*f).coerceIn(1f,10f);slide(0f,0f);Log.i(LOG,"Study zoom $zoom")}
    LaunchedEffect(x,y,zoom){
        val cx=x;val cy=y;val z=zoom
        delay(55)
        try{
            image=withContext(Dispatchers.IO){
                @Suppress("DEPRECATION")
                val dec=context.assets.open("painting.jpg").use{requireNotNull(BitmapRegionDecoder.newInstance(it,false))}
                try{
                    val width=dec.width;val height=dec.height
                    val w=(width/z).roundToInt();val h=(height/z).roundToInt()
                    val left=(cx*width-w*.5f).roundToInt().coerceIn(0,width-w)
                    val top=(cy*height-h*.5f).roundToInt().coerceIn(0,height-h)
                    val region=Rect(left,top,left+w,top+h)
                    val options=BitmapFactory.Options().apply{inSampleSize=when{w>4096->4;w>2440->2;else->1};inScaled=false}
                    requireNotNull(dec.decodeRegion(region,options)).asImageBitmap()
                }finally{dec.recycle()}
            }
            ready=true
        }catch(e:CancellationException){throw e}
         catch(e:Exception){fail=true;Log.e(LOG,"Study",e)}
    }
    Column(Modifier.fillMaxSize().clip(frameShape).background(green).padding(25.dp,14.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.SpaceBetween){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            Line("乔治·修拉　大碗岛的星期天下午",26)
            Line(if(fail)"原画暂时无法读取" else if(ready)"放大后拖动画面　·　"+((zoom*10).roundToInt()/10f)+" ×" else "正在展画",25,brass)
        }
        val area=Modifier.size(1240.dp,823.dp).pointerInput(zoom){
            detectDragGestures{change,drag->change.consume();slide(-drag.x/size.width/zoom,-drag.y/size.height/zoom)}
        }
        if(image!=null)Image(image!!,"画作细节",area,contentScale=ContentScale.FillBounds)
        else Plate("preview.jpg","大碗岛的星期天下午",area)
        Row(horizontalArrangement=Arrangement.spacedBy(25.dp)){
            Choice("远一点",166,28){change(.65f)}
            Choice("近一点",166,28,true){change(1.54f)}
            Choice("看全画",166,28){change(.01f)}
            Choice("合上",154,28){nav.closeWindowContainer()}
        }
    }
}

@Composable internal fun Prints(done:Boolean,short:Boolean=false){
    val spacer=if(short)16.dp else 24.dp
    Column(Modifier.background(Color(0xf71b3029),frameShape).padding(41.dp,28.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(spacer)){
        Line("画里还是星期天",if(short)39 else 47,ivory,4.1f)
        Row(horizontalArrangement=Arrangement.spacedBy(38.dp)){
            for(i in 0..1)Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)){
                Box(Modifier.rotate(if(i==0)-2.6f else 2.2f).background(paper).padding(13.dp)){
                    Plate(if(i==0)"print-indigo.jpg" else "print-ochre.jpg",if(i==0)"五月" else "三月",
                        if(short)Modifier.size(414.dp,310.dp) else Modifier.size(477.dp,358.dp))
                }
                Line(if(i==0)"2026.05.22　星期五" else "2022.03.07　星期一",25,brass)
            }
        }
        Line("芝加哥艺术博物馆",25,ivory,2f)
        Line("我以为，见到四年前的自己，我会有好多话想说。",30)
        Line(if(done)"真见了，只想陪他在这儿多站一会儿。" else "　",31,brass)
    }
}
@Composable internal fun Album(book:Diary){
    val nav=LocalSpatialNavigator.current
    DisposableEffect(Unit){book.printsOpen=true;onDispose{book.printsOpen=false}}
    Column(Modifier.fillMaxSize().clip(frameShape).background(green),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
        Prints(true)
        Choice("合上相簿",230,30){nav.closeWindowContainer()}
    }
}
