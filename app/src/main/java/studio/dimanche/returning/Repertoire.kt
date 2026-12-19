package studio.dimanche.returning

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.ecs.resource.*
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.core.math.Quat
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.nio.ByteBuffer
import kotlin.math.*

internal typealias V = Vector3
internal const val LOG="Dimanche"
internal val Entity.pose get()=requireNotNull(components[TransformComponent::class.java])
internal fun Entity.attach(next:Entity=Entity()):Entity{
    if(!addChild(next)){next.destroy();error("Could not mount object")}
    return next
}
internal fun Entity.at(x:Float,y:Float,z:Float)=apply {pose.position=V(x,y,z)}
internal fun Entity.size(k:Float)=apply {pose.scaleVector=V(k,k,k)}
internal fun Entity.stretch(x:Float,y:Float,z:Float)=apply {pose.scaleVector=V(x,y,z)}
internal fun Entity.look(yaw:Float=0f,pitch:Float=0f,roll:Float=0f)=apply {
    pose.eulerAngles=EulerAngles(pitch*360f/TURN,yaw*360f/TURN,roll*360f/TURN)
}
internal fun Entity.fade()=OpacityControllerComponent().also {components.set(it)}
internal fun JSONArray.f(i:Int)=getDouble(i).toFloat()
internal fun JSONArray.rows()=List(length()){getJSONArray(it)}
internal fun JSONArray.numbers()=FloatArray(length()){f(it)}
internal fun JSONObject.list(key:String)=getJSONArray(key).rows()
internal fun JSONObject.floats(key:String)=getJSONArray(key).numbers()

/** Each DMT block is a list of 24-byte vertices followed by unsigned short indices.
 * Vertices store XYZ/UV float32 and linear, normalized RGBA8 in little endian order.
 * The descriptor and temporary buffers never outlive the upload.
 */
private fun decodePart(data:ByteArray,header:JSONObject,key:String):MeshResource{
    val v=header.getInt("n");val i=header.getInt("i")
    require(v in 3..65535 && i in 3..1000000 && i%3==0 && data.size==v*24+i*2)
    val b=header.floats("b")
    val center=V((b[0]+b[3])*.5f,(b[1]+b[4])*.5f,(b[2]+b[5])*.5f)
    val ext=V((b[3]-b[0])*.5f+.003f,(b[4]-b[1])*.5f+.003f,(b[5]-b[2])*.5f+.003f)
    val fmt=RawMeshDescriptorBuilder().use{descriptor->
        descriptor.streamLayout(RawMeshStreamLayout(stride=24))
            .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.POSITION,MeshVertexAttributeType.FLOAT3))
            .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.UV0,MeshVertexAttributeType.FLOAT2,recordByteOffset=12))
            .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.COLOR,MeshVertexAttributeType.UBYTE4,isNormalized=true,recordByteOffset=20))
            .indexType(MeshIndexSizeType.UNSIGNED_SHORT).vertexCount(v).indexCount(i)
            .boundingBox(BoundingBox(center,ext)).addSubMesh(0,i,0,key).build()
    }
    fun copy(buffer:ByteBuffer,from:Int,bytes:Int):Boolean{
        if(buffer.remaining()<bytes)return false
        buffer.put(data,from,bytes);return true
    }
    return fmt.use{
        RawMesh.create(it).use{raw->
            check(raw.populateVertexBuffer(0){out->copy(out,0,24*v)})
            check(raw.populateIndicesBuffer{out->copy(out,24*v,2*i)})
            MeshResource.createWithRawMesh(raw,key)
        }
    }
}

internal class Repertoire:Closeable{
    private val stock=mutableListOf<Closeable>()
    private val textures=mutableMapOf<String,TextureResource>()
    private val materials=mutableMapOf<String,UnlitMaterial>()
    private data class Block(val mesh:MeshResource,val paint:UnlitMaterial)
    private val shapes=mutableMapOf<String,List<Block>>()
    lateinit var data:JSONObject
    lateinit var map:MapData
    private var closed=false
    // A model can be temporarily invisible, or absent until the next
    // bend. SDK scene-scoped references may close when the last instance
    // disappears. Keep one explicit owner for the entire stage lifetime.
    private fun <T:Resource>keep(item:T):T{
        stock.add(item)
        item.toGlobal()
        return item
    }
    private fun paint(assets:AssetManager,h:JSONObject):UnlitMaterial{
        val tex=h.getString("texture")
        val path=if(tex.startsWith("../"))tex.removePrefix("../") else "river/$tex"
        val alpha=h.getString("alpha");val wrap=h.getString("wrap")
        return materials.getOrPut("$tex-$alpha-$wrap"){
            val image=textures.getOrPut(path){
                val opts=BitmapFactory.Options().apply{
                    inScaled=false;inPremultiplied=false;inPreferredConfig=Bitmap.Config.ARGB_8888
                }
                val bmp=assets.open(path).use{requireNotNull(BitmapFactory.decodeStream(it,null,opts))}
                try {
                    val spec=TextureCreateOption().apply{mipmapMode=TextureMipmapMode.GENERATE_ALL}
                    keep(TextureResource.create(bmp,spec))
                }finally{bmp.recycle()}
            }
            val mode=when(alpha){
                "cut"->BlendingMode.MASKED
                ""->BlendingMode.OPAQUE
                else->BlendingMode.TRANSPARENT
            }
            val mat=keep(UnlitMaterial.create(mode))
            mat.setApplyToneMapping(false)
            mat.setCullingMode(MaterialCullingMode.NONE)
            if(alpha=="cut")mat.setOpacityThreshold(if(tex=="flowers.png").24f else .32f)
            if(mode==BlendingMode.TRANSPARENT){
                mat.setDepthWrite(false);mat.setDepthTest(true)
                mat.setOpacity(if(tex=="glaze.png").73f else .98f)
            }
            val repeat=when(wrap){
                "edge"->SamplerWrapMode.CLAMP_TO_EDGE
                "mirror"->SamplerWrapMode.MIRRORED_REPEAT
                else->SamplerWrapMode.REPEAT
            }
            val sampler=MaterialTextureSampler().apply{
                sWrapMode=repeat;tWrapMode=repeat;minFilter=SamplerMinFilter.LINEAR_MIPMAP_LINEAR
            }
            mat.setBaseColorTextureParameter(MaterialTextureParameter(image,sampler))
            mat
        }
    }
    suspend fun load(assets:AssetManager){
        check(!closed&&stock.isEmpty())
        val begin=android.os.SystemClock.elapsedRealtime()
        data=assets.open("river/layout.json").bufferedReader().use{JSONObject(it.readText())}
        require(data.getInt("version")==1)
        map=MapData(data.floats("piers"),data.floats("bridges"),
            data.list("coins").map{Sun(it.f(0),it.f(1),it.f(2),it.getInt(3))},
            data.list("trees").map{Trunk(it.f(1),it.f(2),it.f(4)*.44f)})
        val sets=data.getJSONObject("meshes")
        for(name in sets.keys()){
            currentCoroutineContext().ensureActive()
            val series=sets.getJSONArray(name)
            shapes[name]=List(series.length()){j->
                val h=series.getJSONObject(j)
                val bytes=assets.open("river/"+h.getString("file")).use{it.readBytes()}
                val m=keep(decodePart(bytes,h,"island.$name.$j"))
                Block(m,paint(assets,h))
            }
        }
        Log.i(LOG,"Loaded ${shapes.size} shapes, ${textures.size} textures in ${android.os.SystemClock.elapsedRealtime()-begin} ms")
    }
    fun place(parent:Entity,name:String):Entity{
        val e=parent.attach()
        stamp(e,name)
        return e
    }
    fun stamp(e:Entity,name:String){
        require(!closed)
        for((j,p)in shapes.getValue(name).withIndex()){
            val part=if(j==0)e else e.attach()
            part.components.set(ModelComponent(p.mesh,p.paint))
        }
    }
    override fun close(){
        if(closed)return
        closed=true
        stock.asReversed().forEach{runCatching{it.close()}}
        Log.i(LOG,"Released ${stock.size} resources")
        stock.clear();shapes.clear();textures.clear();materials.clear()
    }
}

/** Local skeletal pose clips are sampled from Three.js' two-bone solver at
 * build time. Interpolate rigid transforms; no animated image cards. */
internal class Performer(book:Repertoire,parent:Entity,retro:Boolean=false){
    val root=parent.attach()
    private val desc=book.data.getJSONObject(if(retro)"past" else "hero")
    private val parts=desc.list("pieces").map{book.place(root,it.getString(0)) to it.getString(1)}
    private val data=desc.getJSONObject("clips")
    private class Key(a:JSONArray){
        val p=V(a.f(0),a.f(1),a.f(2))
        val q=Quat(a.f(3),a.f(4),a.f(5),a.f(6))
        val s=V(a.f(7),a.f(8),a.f(9))
    }
    private val clips=data.keys().asSequence().associateWith{name->
        data.list(name).map{frame->frame.rows().map(::Key)}
    }
    private var signature=""
    fun play(name:String,phase:Float,showBody:Boolean=true,left:Float=phase,right:Float=phase,boost:Float=0f,flap:Float=phase){
        val single=when{
            name!="pull"->null
            left>0f&&right==0f->"pullPort"
            right>0f&&left==0f->"pullStarboard"
            else->null
        }
        val clip=clips.getValue(single?:name)
        val rush=if(boost>.003f&&single==null)clips[name+"Fast"]else null
        val sig=name+showBody
        val transition=sig!=signature
        signature=sig
        for((i,node)in parts.withIndex()){
            val (obj,group)=node
            val active=when(group){
                "boat"->name=="pull"||name=="soar"
                "oars"->name=="pull"
                "bike"->name=="ride"||name=="pedal"
                "wings"->name=="soar"||name=="glide"||name=="pedal"
                else->showBody
            }
            if(transition)obj.enabled=active
            if(!active)continue
            if(!transition&&(group=="boat"||group=="bike"&&i==21))continue
            val cycle=when{
                single!=null->max(left,right)
                group=="wings"->flap
                group=="oars"->if(i==24)left else right
                name=="pull"&&i in 3..5->left
                name=="pull"&&i in 9..11->right
                else->phase
            }
            val u=(cycle-floor(cycle))*clip.size
            val index=u.toInt().coerceIn(0,clip.lastIndex)
            val a=clip[index][i];val b=clip[(index+1)%clip.size][i]
            val f=u-index
            val pose=obj.pose
            val x=mix(a.p.x,b.p.x,f);val y=mix(a.p.y,b.p.y,f);val z=mix(a.p.z,b.p.z,f)
            val turn=Quat.slerp(a.q,b.q,f)
            if(rush!=null&&group=="body"){
                val c=rush[index][i];val d=rush[(index+1)%clip.size][i]
                pose.position=V(mix(x,mix(c.p.x,d.p.x,f),boost),mix(y,mix(c.p.y,d.p.y,f),boost),mix(z,mix(c.p.z,d.p.z,f),boost))
                pose.quaternion=Quat.slerp(turn,Quat.slerp(c.q,d.q,f),boost)
            }else{
                pose.position=V(x,y,z)
                pose.quaternion=turn
            }
            // A bent elbow and a running leg change segment length. Blend
            // scale as well as position so the cuff stays at the wrist.
            if(transition||a.s!=b.s||group=="body"){
                fun scale(k:Key,l:Key)=V(mix(k.s.x,l.s.x,f),mix(k.s.y,l.s.y,f),mix(k.s.z,l.s.z,f))
                val base=scale(a,b)
                pose.scaleVector=if(rush!=null&&group=="body"){
                    val peak=scale(rush[index][i],rush[(index+1)%clip.size][i])
                    V(mix(base.x,peak.x,boost),mix(base.y,peak.y,boost),mix(base.z,peak.z,boost))
                }else base
            }
        }
    }
}
