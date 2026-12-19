package studio.dimanche.returning

import android.app.Application
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.*
import com.pico.spatial.ui.platform.containers.*
import com.pico.spatial.ui.platform.stub.SpatialLaunchActivity

class GalleryActivity: SpatialLaunchActivity()

internal const val HALL="Home"
internal const val ISLE="Island"
internal const val LOUPE="Study"
internal const val ALBUM="Album"
internal const val LEAF="Souvenir"
internal class Diary(private val prefs:SharedPreferences){
    var preparing by mutableStateOf(false)
    var inside by mutableStateOf(false)
    var loupeOpen by mutableStateOf(false)
    var printsOpen by mutableStateOf(false)
    var muted by mutableStateOf(prefs.getBoolean("muted",false))
        private set
    var state by mutableStateOf(prefs.getString("walk",null))
        private set
    var seen by mutableStateOf(prefs.getBoolean("seen",false))
        private set
    var error by mutableStateOf("")
    var fresh=false
    var arriving:Repertoire?=null
    fun mute(){muted=!muted;prefs.edit().putBoolean("muted",muted).apply()}
    fun save(q:Journey){
        val text=q.save()
        if(text==state)return
        state=text
        if(q.met)seen=true
        prefs.edit().putString("walk",text).putBoolean("seen",seen).apply()
    }
}

class DimancheApp:Application(){
    override fun onCreate(){
        super.onCreate()
        Log.i(LOG,"Start / Spatial SDK / 1.0.1")
        val book=Diary(getSharedPreferences("afternoon",MODE_PRIVATE))
        launch{
            DefaultWindowContainer {
                PicoTheme { Box(Modifier.windowConstraints(1376.dp,992.dp)){Gallery(book)} }
            }
            WindowContainer(id=LOUPE,form=Form.Planar,defaultSize=WindowContainerSize(1344.dp,980.dp),
                enableMaterialBackground=false,placement={
                    containers.firstOrNull{it.id==HALL}?.let{Placement.left(it,54.dp)}?:Placement.none()
                }){
                PicoTheme {Box(Modifier.windowConstraints(1344.dp,980.dp)){Study(book)}}
            }
            WindowContainer(id=ALBUM,form=Form.Planar,defaultSize=WindowContainerSize(1240.dp,882.dp),
                enableMaterialBackground=false,placement={
                    containers.firstOrNull{it.id==HALL}?.let{Placement.right(it,54.dp)}?:Placement.none()
                }){
                PicoTheme {Box(Modifier.windowConstraints(1240.dp,882.dp)){Album(book)}}
            }
            Stage(id=ISLE){PicoTheme {PaintedStage(book)}}
        }
    }
}
@Composable internal fun activeScene():Boolean{
    val owner=LocalLifecycleOwner.current
    var active by remember(owner){mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))}
    DisposableEffect(owner){
        val observer=LifecycleEventObserver{_,_->active=owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)}
        owner.lifecycle.addObserver(observer)
        onDispose{owner.lifecycle.removeObserver(observer)}
    }
    return active
}
