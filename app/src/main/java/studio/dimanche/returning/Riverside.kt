package studio.dimanche.returning

import com.pico.spatial.core.ecs.Entity
import org.json.JSONArray
import java.io.Closeable
import kotlin.math.*

private fun Entity.show(yes:Boolean){
    if(enabled!=yes)enabled=yes
}

private class Grove(val book:Repertoire,val banks:Entity){
    private class Tree(a:JSONArray){
        val variant=a.getInt(0);val x=a.f(1);val z=a.f(2);val yaw=a.f(3);val k=a.f(4)
        var obj:Entity?=null
        var near=false
    }
    private val all=book.data.list("trees").map{Tree(it)}
    // Each pooled entity permanently owns a single ModelComponent.
    // Far/near changes only swap enabled instances, never rebind the mesh.
    private val unused=Array(8){ArrayDeque<Entity>()}
    private fun key(t:Tree) = t.variant+(if(t.near)4 else 0)
    private fun recycle(t:Tree){
        val e=t.obj?:return
        e.enabled=false
        unused[key(t)].addLast(e)
        t.obj=null
    }
    private var lastX=1000f;private var lastZ=1000f;private var lastAngle=0f;private var lastArm=0f
    fun update(q:Journey,view:SightLine){
        if(abs(q.x-lastX)<.62f&&abs(q.z-lastZ)<.62f&&abs(q.yaw-lastAngle)<.1f&&abs(view.arm-lastArm)<.1f)return
        lastX=q.x;lastZ=q.z;lastAngle=q.yaw;lastArm=view.arm
        for(t in all){
            val dx=t.x-q.x;val dz=t.z-q.z
            val d2=dx*dx+dz*dz
            if(d2>76f*76f){recycle(t);continue}
            if(d2>68f*68f&&t.obj==null)continue
            val close=d2<(if(t.near)22f*22f else 17f*17f)
            if(close!=t.near){recycle(t);t.near=close}
            if(t.obj==null){
                val slot=unused[key(t)]
                val name=if(close)"canopy" else "linden"
                val obj=slot.removeLastOrNull()?:book.place(banks,name+t.variant)
                obj.at(t.x,.35f,t.z).size(t.k).look(t.yaw)
                obj.enabled=true
                t.obj=obj
            }
            if(d2<105f||t.obj?.enabled==false){
                val blocked=view.blocks(t.x,t.z,.5f*t.k+.25f)
                t.obj?.show(!blocked)
            }
        }
    }
}

private class Wayfarer(val id:Int,a:JSONArray,cast:JSONArray){
    val code=a.getInt(0)
    private val ref=cast.getJSONObject(code)
    val visitor=Local(id,code,ref.getString("title"),ref.getString("line"),ref.getString("again"))
    val joints=ref.getJSONArray("joints")
    val kind=ref.getString("kind")
    val baseX=a.f(1);val baseZ=a.f(2);val k=a.f(3)
    var yaw=a.f(4)
    private val dx=a.f(5);private val dz=a.f(6);private val sway=a.f(7);private val rate=a.f(8)
    private val walking=dx!=0f||dz!=0f
    private var clock=0f
    private var moveX=0f;private var moveZ=0f
    var x=baseX;var z=baseZ
    fun move(q:Journey,dt:Float):Float{
        val d=hypot(q.x-x,q.z-z)
        if(walking){
            if(q.salute!=id||q.greetingUntil<q.time)clock+=dt*smooth((d-1.7f)/1.3f)
            val u=clock*rate
            x=baseX+dx*sin(u)+sway*(sin(u*2f+.1f)-.1f)
            z=baseZ+dz*sin(u)
            // Walker takes a short step out of the path of an approaching rider.
            val c=cos(q.yaw);val h=sin(q.yaw)
            val across=c*(x-q.x)+h*(z-q.z)
            val ahead=h*(x-q.x)-c*(z-q.z)
            val step=if(!q.aloft&&q.speed>.35f&&d<6f&&ahead>-.92f&&abs(across)<1.24f){
                (if(across<0f)-1f else 1f)*(1.24f-abs(across))*smooth((2.89f+q.speed*.22f-ahead)*.72f)
            }else 0f
            val rate=1f-exp(-dt*(if(step==0f)2.8f else 6f))
            moveX=mix(moveX,c*step,rate);moveZ=mix(moveZ,h*step,rate)
            x+=moveX;z+=moveZ
            val forward=atan2(dx*cos(u)+sway*2f*cos(2f*u+.1f),dz*cos(u))
            val face=if(d<2.6f)atan2(q.x-x,q.z-z)else forward
            yaw+=wrap(face-yaw).coerceIn(-3f*dt,3f*dt)
        }
        return d
    }
    inner class Figure(book:Repertoire,banks:Entity){
        val root=banks.attach().size(k)
        private val limb=mutableMapOf<Int,Entity>()
        private val animal=kind=="dog"
        private val reader=kind=="reader"
        init{
            val w=if(animal).62f else if(reader).83f else 1f
            book.place(root,"shade").at(0f,.009f,0f).stretch(1.21f*w,1f,.96f*w)
            for(i in 0 until joints.length()){
                val no=joints.getInt(i)
                val hinge=when(no){
                    1->if(animal)V(0f,.41f,.2f)else V(0f,if(reader).73f else 1.4f,0f)
                    3->V(.214f,1.316f,0f)
                    4,5->V(0f,.9f,0f)
                    6->V(-.245f,1.12f,.21f)
                    8,9->V(0f,.413f,0f)
                    10->V(0f,.448f,-.261f)
                    else->V(0f,0f,0f)
                }
                val node=if(no==0)root else root.attach().at(hinge.x,hinge.y,hinge.z)
                book.place(node,"guest${code}p$no").at(-hinge.x,-hinge.y,-hinge.z)
                limb[no]=node
            }
        }
        fun tick(q:Journey,d:Float){
            val t=q.time;val walk=walking&&d>2.1f&&(q.salute!=id||t>q.greetingUntil)
            val greet=q.salute==id&&t<q.greetingUntil
            val cycle=if(animal)9.3f else 4.3f
            val gait=if(walk)sin(clock*cycle+id*.79f)else 0f
            root.at(x,.352f+.024f*abs(gait),z).look(yaw)
            if(d>18f)return
            val breath=sin(t*1.62f+id*3f)
            val turn=if(d<4.2f)wrap(atan2(q.x-x,q.z-z)-yaw).coerceIn(-.95f,.95f)else breath*.13f
            limb[1]?.look(turn,if(animal)breath*.36f else if(greet)breath*.19f else breath*.037f)
            limb[3]?.look(0f,if(greet)-1.97f+sin(6.8f*t)*.22f else .267f*gait,if(greet).32f else 0f)
            limb[4]?.look(0f,-.33f*gait);limb[5]?.look(0f,.33f*gait)
            limb[6]?.look(0f,0f,.048f*breath)
            limb[8]?.look(0f,.48f*gait);limb[9]?.look(0f,-.48f*gait)
            limb[10]?.look(sin((if(greet)12f else 6.8f)*t+id)*.63f)
        }
    }
    var figure:Figure?=null
}

private class Regatta(val book:Repertoire,val banks:Entity){
    val boats=book.data.list("boats").mapIndexed{i,a->a.numbers() to book.place(banks,"sail"+i%3).size(a.f(2))}
    private val glaze=book.place(banks,"glaze")
    private val glint=book.place(banks,"glaze")
    private val rings=Array(10){book.place(banks,"ring").apply{enabled=false}}
    private val started=FloatArray(rings.size){-10f}
    private var last=-10f;private var cursor=0
    fun speak(q:Journey,side:Float){
        val idx=cursor++%rings.size;started[idx]=q.time
        val x=q.x+cos(q.yaw)*side;val z=q.z+sin(q.yaw)*side
        rings[idx].at(x,.021f,z).size(.12f).enabled=true
    }
    fun tick(q:Journey){
        val t=q.time
        glaze.at(0f,0f,1.1f*sin(t*.35f))
        glint.at(.037f*sin(t),.003f,2.2f+1.42f*cos(t*.41f)).stretch(1f,1f,.87f)
        for((i,pair)in boats.withIndex()){
            val (a,e)=pair
            e.show(abs(q.z-a[1])<99f)
            if(abs(q.z-a[1])<99f){
                val u=t*a[4]+i*1.625f
                e.at(a[0]+.63f*sin(u*.8f),.019f*sin(t*1.29f+i*2f),a[1]+3.64f*cos(u))
                    .look(a[3]+.14f*sin(u+.81f),0f,.026f*sin(t*1.21f+i))
            }
        }
        if(q.mode==Travel.BOAT&&!q.aloft&&t-last>.38f-.17f*q.pace&&abs(q.speed)>.25f){
            last=t
            if(q.left>.04f&&q.left<.54f)speak(q,-1.78f)
            if(q.right>.04f&&q.right<.54f)speak(q,1.78f)
            speak(q,0f)
        }
        rings.forEachIndexed{i,e->
            val td=t-started[i]
            if(td>=0f&&td<1.33f)e.stretch(.15f+td,1f,.11f+td*.81f)else e.show(false)
        }
    }
}

private class Dots(val book:Repertoire,val banks:Entity){
    private val nodes=mutableMapOf<Int,Entity>()
    private val spare=ArrayDeque<Entity>()
    fun tick(q:Journey){
        for((id,a)in q.map.seeds.withIndex()){
            val d=hypot(a.x-q.x,a.z-q.z)
            val node=nodes[id]
            if(a.found||d>42f){
                if(node!=null){nodes.remove(id);node.enabled=false;spare.add(node)}
                continue
            }
            val dot=node?: (spare.removeLastOrNull()?:banks.attach().also{
                book.place(it,"sun");book.place(it,"aureole")
            }).also{it.enabled=true;nodes[id]=it}
            dot.at(a.x,a.y+.084f*sin(q.time*2.1f+id),a.z).look(atan2(q.x-a.x,q.z-a.z))
            dot.size((1f+.07f*cos(q.time*3f+id))*(1f+smooth((d-8f)/24f)*.57f))
        }
    }
}

/** The player is in local tracking space. There is no scripted camera roll,
 * and no code ever overrides the SDK's eye transforms. Locomotion translates
 * the scene under an inverse heading, leaving physical head motion intact.
 */
internal class Riverside(private val book:Repertoire,val q:Journey):Closeable{
    val root=Entity()
    private val morning=root.attach()
    private val sky=book.place(morning,"sky").size(104f)
    private val compass=morning.attach()
    private val banks=compass.attach()
    private val grove=Grove(book,banks)
    private val lights=Dots(book,banks)
    private val regatta=Regatta(book,banks)
    private val actor=Performer(book,banks)
    private val shadow=book.place(banks,"shade")
    private val castShadow=book.place(banks,"shade")
    private val wake=book.place(banks,"wake")
    private val breeze=book.place(banks,"gust")
    // Sparse, translucent brush strokes at different physical depths.
    // The projected centre, headset FOV and head tracking are left untouched.
    private val wind=Array(2){i->book.place(morning,"airflow$i")}
    private val windOpacity=wind.map{it.fade()}
    private var flowPhase=0f
    private val portraitShadow=book.place(banks,"shade").at(ECHO_X+.78f,.363f,ECHO_Z+.56f).stretch(2.95f,1f,.78f).look(-.59f)
    private val younger=Performer(book,banks,true)
    private val here=book.place(banks,"shade").at(ECHO_X,.363f,ECHO_Z).stretch(1.1f,1f,.94f)
    private val meadow=book.data.list("land").map{
        val id=it.getInt(0)
        Triple(it.f(2),book.place(banks,"bank$id"),if(it.getBoolean(3))book.place(banks,"field$id")else null)
    }
    private val spans=q.map.bridges.mapIndexed{i,z->z to book.place(banks,"bridge$i")}
    private val visitors=book.data.list("people").mapIndexed{i,a->Wayfarer(i,a,book.data.getJSONArray("cast"))}
    private val gallery=root.attach()
    private val gate=gallery.attach().at(.042f,1.892f,-5.074f)
    private val walls=book.place(gallery,"walls")
    private val portrait=Performer(book,gallery,true)
    private val floorShadow=book.place(gallery,"shade").at(-1.884f,.015f,-4.47f).stretch(1.42f,1f,.91f)
    private val gateOpacity=gate.fade()
    private var opening=if(q.moment==Moment.BANK&&!q.met&&q.count==0&&abs(q.z-6f)<.01f)0f else 4f
    val arrived get()=opening>=2.5f
    private var accumulator=0f
    private var lastCensus=0f
    private var closed=false
    init{
        book.place(banks,"seine");book.place(banks,"stipple")
        book.place(banks,"floor0");book.place(banks,"floor1");book.place(banks,"piers")
        book.place(gate,"frame");book.place(gate,"art")
        portrait.root.at(-1.883f,.014f,-4.462f).look(3.42f).size(1.044f)
        younger.root.at(ECHO_X,.352f,ECHO_Z)
        sky.at(0f,1.55f,0f)
        render(0f,true)
    }
    fun update(dt:Float){
        if(closed||q.paused)return
        opening+=dt
        if(arrived){
            val n=ceil(dt*60f).toInt().coerceAtLeast(1)
            repeat(n){q.step(dt/n)}
        }
        render(dt,false)
    }
    fun sync(){render(0f,true)}
    private fun render(dt:Float,force:Boolean){
        val photo=q.moment==Moment.CAMERA||q.moment==Moment.DEVELOP||q.moment==Moment.PRINTS
        val show=photo||!arrived
        morning.show(!photo)
        gallery.show(show)
        if(show){
            walls.show(photo);portrait.root.show(photo);floorShadow.show(photo)
            if(photo){
                gateOpacity.opacity=1f;gate.at(.042f,1.892f,-5.074f)
                val depth=if(q.moment==Moment.PRINTS)-1.85f else 5.05f-5.21f/q.zoom
                gallery.at(.476f+q.frameX,.04f+q.frameY,depth)
                portrait.play("print",q.time*.32f)
            }else{
                val k=smooth((opening-.25f)/2.22f)
                gallery.at(0f,0f,0f)
                gate.at(0f,1.63f,-3.2f+k*2.52f)
                gateOpacity.opacity=1f-smooth((opening-1.2f)/1.22f)
            }
        }
        if(photo)return
        val t=q.time
        val boating=q.mode==Travel.BOAT
        val third=(!q.closeView||q.moment==Moment.OFFER)
        val behind=if(third)(if(boating)6.78f else 4.26f)+q.air*1.37f else 0f
        val up=if(third)(if(boating).626f else .123f)+q.air*.373f else if(boating)-.29f else 0f
        val offset=if(third&&q.mode==Travel.BIKE&&!q.aloft)-.58f else 0f
        val asking=q.moment==Moment.OFFER
        val view=if(asking)q.yaw+1.374f else q.yaw
        if(asking){
            compass.at(0f,-.128f,-4.25f).look(view)
            banks.at(-(q.x+ECHO_X)*.5f,-q.elevation,-(q.z+ECHO_Z)*.5f)
        }else {
            compass.at(offset,-up,-behind).look(view)
            banks.at(-q.x,-q.elevation,-q.z)
        }
        sky.look(view)
        val visible=third||q.aloft||q.mode!=Travel.WALK
        actor.root.show(visible)
        if(visible){
            val beat=when{
                q.aloft->when(q.mode){Travel.BOAT->"soar";Travel.BIKE->"pedal";else->"glide"}
                boating->"pull"
                q.mode==Travel.BIKE->"ride"
                abs(q.speed)>.12f->"walk"
                else->"still"
            }
            val phase=when(beat){
                "walk"->q.gait
                "ride","pedal"->q.pedalling
                "pull"->max(q.left,q.right)
                "soar","glide"->q.wingPhase
                else->t*.337f
            }
            actor.root.at(q.x,q.elevation,q.z).look(-q.yaw)
            actor.play(beat,phase,third,q.left,q.right,q.pace,q.wingPhase)
        }
        shadow.show(!q.aloft)
        if(!q.aloft)shadow.at(q.x,q.groundY+.014f,q.z).look(-q.yaw)
            .stretch(if(boating)1.87f else 1.2f,1f,if(boating)4.6f else 1.13f)
        val grounded=!q.aloft&&!boating
        castShadow.show(grounded)
        if(grounded)castShadow.at(q.x+.82f,q.groundY+.015f,q.z+.60f)
            .look(-.62f).stretch(3.19f,1f,if(q.mode==Travel.BIKE)1.27f else .89f)
        val skimming=boating&&!q.aloft&&abs(q.speed)>.32f
        wake.show(skimming)
        if(skimming)wake.at(q.x,.036f,q.z).look(-q.yaw).stretch(.98f+sin(q.time*4.2f)*.045f,1f,.53f+abs(q.speed)*.071f)
        val racing=third&&!q.slow&&q.fast&&q.rush>.36f&&q.speed>2f
        breeze.show(racing)
        if(racing)breeze.at(q.x,q.elevation+.05f,q.z).look(-q.yaw)
            .stretch(if(boating)1.5f else .93f,1f,q.rush*(.92f+sin(q.time*8.12f)*.08f))
        val forceOfWind=q.lift*smooth((q.speed-2.85f)/3.5f)
        if(forceOfWind>.002f)flowPhase=(flowPhase+dt*(.56f+q.speed*.046f))%1f
        for(i in wind.indices){
            val w=wind[i]
            val u=(flowPhase+i*.5f)%1f
            val alpha=forceOfWind*(.5f-.5f*cos(u*TURN))*(if(third).48f else .29f)
            w.show(alpha>.002f)
            if(alpha>.002f){
                w.at(0f,1.65f,.875f*u)
                windOpacity[i].opacity=alpha
            }
        }
        val d=hypot(q.x-ECHO_X,q.z-ECHO_Z)
        val known=q.count>=NEED&&d<55f
        here.show(known);portraitShadow.show(known);younger.root.show(known)
        if(known){
            younger.root.look(if(q.met)1.57f else atan2(ECHO_X-q.x,ECHO_Z-q.z))
            if(!q.met&&!asking&&d<14f)younger.play("wave",t*.97f)else younger.play("still",t*.337f)
        }
        accumulator+=dt
        if(accumulator<.039f&&!force)return
        val tick=accumulator;accumulator=0f
        val line=if(asking)SightLine((q.x+ECHO_X)*.5f,(q.z+ECHO_Z)*.5f,view,4.25f,0f)
                 else SightLine(q.x,q.z,view,behind,offset)
        grove.update(q,line);lights.tick(q);regatta.tick(q)
        lastCensus+=tick
        if(lastCensus>.15f||force){
            lastCensus=0f
            for((z,bank,flowers)in meadow){
                bank.show(abs(z-q.z)<107f);flowers?.show(abs(z-q.z)<46f)
            }
            for((z,e)in spans)e.show(abs(q.z-z)<99f)
        }
        var nearest:Local?=null
        var min=3.63f
        for(o in visitors){
            if(abs(o.baseZ-q.z)>52f||abs(o.baseX-q.x)>55f){o.figure?.root?.show(false);continue}
            val dist=o.move(q,tick)
            val radius=if(o.kind=="lady")1.34f else if(o.kind=="dog").37f else .69f
            val obstructs=dist<10f&&q.elevation<2.8f&&line.blocks(o.x,o.z,radius*o.k+.22f)
            if(dist>35f||obstructs){o.figure?.root?.show(false);continue}
            val e=o.figure?:o.Figure(book,banks).also{o.figure=it;it.root.enabled=false}
            val appeared=!e.root.enabled
            if(appeared)e.root.show(true)
            if(appeared||dist<16f||lastCensus==0f||force)e.tick(q,dist)
            if(dist<min&&q.mode!=Travel.BOAT&&!q.aloft){nearest=o.visitor;min=dist}
        }
        q.closest=nearest
    }
    override fun close(){
        if(closed)return
        closed=true
        runCatching{root.destroy()}
        book.close()
    }
}
