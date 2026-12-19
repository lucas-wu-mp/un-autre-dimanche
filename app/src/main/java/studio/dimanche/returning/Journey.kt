package studio.dimanche.returning

import kotlin.math.*

internal const val TURN = 6.28318530718f
internal const val NEED = 6
internal const val ECHO_X = 20f
internal const val ECHO_Z = -100f
internal const val UPSTREAM = -304f
internal const val DOWNSTREAM = 44f
internal fun smooth(t:Float):Float {val u=t.coerceIn(0f,1f);return u*u*(3f-2f*u)}
internal fun mix(a:Float,b:Float,k:Float)=a+(b-a)*k
internal fun wrap(a:Float)=atan2(sin(a),cos(a))

/** Visibility is tested in the direction of the camera boom. The character,
 * the road ahead and the caller in the portrait scene remain in the shot. */
internal class SightLine(private val x:Float,private val z:Float,yaw:Float,val arm:Float,private val offset:Float){
    private val c=cos(yaw);private val h=sin(yaw)
    fun blocks(u:Float,v:Float,radius:Float):Boolean{
        val a=u-x;val b=v-z
        if(arm<.01f)return a*a+b*b<.098f
        val depth=-h*a+c*b
        if(depth<.11f||depth>arm+radius)return false
        val across=c*a+h*b+offset*min(1f,depth/arm)
        return abs(across)<radius
    }
}

internal enum class Travel { WALK, BIKE, BOAT }
internal enum class Moment { BANK, OFFER, CAMERA, DEVELOP, PRINTS }
internal enum class Act {
    GO, BOOST, LEFT, RIGHT, BACK, BIKE, WINGS, USE, OARS, PORT, STARBOARD, RECALL,
    STOP, RESUME, VIEW, ALT_UP, ALT_DOWN, SLOW, STEER, DIRECTION,
    DECLINE, ACCEPT, CLOSER, WIDER, RESET, SHUTTER, STAY, HOME, MUTE, RESET_TRIP
}
internal class Sun(val x:Float,val y:Float,val z:Float,val worth:Int=10) { var found=false }
internal data class Trunk(val x:Float,val z:Float,val r:Float)
internal data class Local(val id:Int,val code:Int,val title:String,val first:String,val second:String)
internal data class Hint(val bearing:String,val text:String,val distance:Int)
internal data class MapData(val piers:FloatArray,val bridges:FloatArray,val seeds:List<Sun>,val trees:List<Trunk>)

/**
 * Metres, radians and seconds. This part is deliberately platform-free.
 * Both the Android controls and the spatial pointer operate these actions.
 * System suspension never leaves a held direction or a running motor behind.
 */
internal class Journey(val map:MapData, val sound:(String)->Unit={}) {
    var moment=Moment.BANK
    var mode=Travel.WALK
    var previousMode=Travel.WALK
    var x=22f; var z=6f; var yaw=0f
    var speed=0f;var cruising=false;var flying=false;var air=0f;var altitude=7f
    var guided=false;var closeView=false;var slow=false
    var fast=false;var rush=0f;var wingPhase=0f
    // Keep step cadence independent of peak ground speed. Integrating the phase
    // avoids a sudden jump in leg position when the rider changes pace.
    var gait=0f;private set
    var cadence=0f;private set
    var pedalling=0f;private set
    var sprintTime=0f;private set
    var surge=0f;private set
    val lift get()=if(slow)0f else surge*(if(closeView).63f else 1f)
    private fun easeOff(){sprintTime=0f;surge=0f}
    val pace get()=rush*if(slow).45f else 1f
    var time=0f;var timer=0f;var distance=0f
    var left=0f;var right=0f;var stepping=0f
    var count=0;var score=0;var met=false
    var zoom=1f;var frameX=0f;var frameY=0f
    var paused=false
    var prompt="";var until=0f;var closest:Local?=null
    var salute=-1;var greetingUntil=0f
    val visited=mutableSetOf<Int>()
    private var lastStop=Float.NaN
    private var allowNext=true
    private var bump=0f
    private var turning=0f
    private var rowImpulse=1f
    private val water get()=abs(x)<16f
    val groundY get()=if(water)0f else .35f
    val elevation get()=mix(groundY,altitude,smooth(air))
    val aloft get()=flying||air>.03f
    val pier get()=map.piers.minByOrNull{abs(z-it)}?:-22f
    val atDock get()=!aloft && hypot((abs(x)-(if(water)10f else 19f))*.72f,z-pier)<8.2f
    val echoReady get()=count>=NEED && !met
    val nearEcho get()=echoReady&&!water&&!aloft&&hypot(x-ECHO_X,z-ECHO_Z)<6.5f
    val caption get()=if(time<until)prompt else ""
    val goText get()=if(cruising)"停下" else if(flying)"滑翔" else when(mode){
        Travel.WALK->"向前走";Travel.BIKE->"骑行";Travel.BOAT->"连续划"
    }
    val context:String get()=when {
        nearEcho->"打招呼"
        atDock->if(mode==Travel.BOAT)"靠岸" else "上船"
        !aloft&&mode!=Travel.BOAT&&closest!=null->"问候"
        else->"循光"
    }
    fun tell(message:String,seconds:Float=3.8f){prompt=message;until=time+seconds}
    fun clearMotion(){easeOff();cadence=0f;cruising=false;fast=false;rush=0f;speed=0f;left=0f;right=0f;stepping=0f;turning=0f;guided=false}
    fun suspend(){clearMotion();if(moment==Moment.BANK)paused=true}
    private fun to(next:Moment){timer=0f;moment=next;clearMotion();paused=false;until=0f}
    private fun stand(xx:Float,zz:Float,m:Travel,angle:Float=0f){
        clearMotion();x=xx;z=zz;mode=m;yaw=angle;flying=false;air=0f
        closest=null;lastStop=pier;allowNext=false
    }
    private fun action(){
        when {
            nearEcho->{
                stand(22.15f,ECHO_Z+1.72f,Travel.WALK,atan2(-2.15f,1.72f))
                to(Moment.OFFER);sound("meet")
            }
            atDock->{
                val s=if(x<0f)-1 else 1;val p=pier
                if(mode==Travel.BOAT){
                    stand(s*22f,p+2.5f,Travel.WALK)
                    tell(if(nearEcho)"岸边的人，似乎在等我。" else "草叶上还留着水。")
                }else{
                    previousMode=mode;stand(s*9.8f,p,Travel.BOAT)
                    tell("向下拖动「划桨」，或轻点「连续划」。",5f)
                }
                sound("switch")
            }
            closest!=null&&mode!=Travel.BOAT&&!aloft->{
                val a=closest?:return
                val fresh=visited.add(a.code)
                if(fresh)score+=5
                salute=a.id;greetingUntil=time+4.6f
                tell(if(fresh)a.first else a.second,5.5f)
                sound("voice")
            }
            else->{
                val target=target()
                if(target==null){tell("一河的日光，都已在口袋里。");return}
                clearMotion();yaw=atan2(target.x-x,z-target.z)
                tell("已经转向日光。轻点前进。",2.7f)
            }
        }
    }
    fun adjust(dx:Float,dy:Float){
        if(moment!=Moment.CAMERA)return
        frameX=(frameX+dx).coerceIn(-.96f,1.27f)
        frameY=(frameY+dy).coerceIn(-.64f,.55f)
    }
    fun row(side:Int=0,strength:Float=1f){
        if(moment!=Moment.BANK||paused||aloft||mode!=Travel.BOAT)return
        if(side<=0&&left<=0f)left=.001f
        if(side>=0&&right<=0f)right=.001f
        rowImpulse=strength.coerceIn(.55f,1.26f)
        sound("row")
    }
    fun act(a:Act) {
        if(a==Act.RESET_TRIP){reset();return}
        if(a==Act.VIEW){if(moment==Moment.BANK)closeView=!closeView;return}
        if(a==Act.SLOW){slow=!slow;easeOff();return}
        if(a==Act.STOP){suspend();return}
        if(a==Act.RESUME){paused=false;return}
        if(a==Act.RECALL){
            stand(22f,(if(echoReady)ECHO_Z else pier)+3.1f,Travel.WALK)
            to(Moment.BANK);tell(if(nearEcho)"那个人还在等我。" else "又回到了栈桥。")
            return
        }
        if(paused)return
        when(moment){
            Moment.OFFER->when(a){
                Act.ACCEPT->{zoom=1f;frameX=0f;frameY=0f;to(Moment.CAMERA);sound("paper")}
                Act.DECLINE->{to(Moment.BANK);tell("他把相机放下，朝河面看了一眼。")}
                else->Unit
            }
            Moment.CAMERA->when(a){
                Act.CLOSER->zoom=(zoom*1.13f).coerceAtMost(1.65f)
                Act.WIDER->zoom=(zoom/1.13f).coerceAtLeast(.8f)
                Act.LEFT->adjust(.18f,0f)
                Act.RIGHT->adjust(-.18f,0f)
                Act.RESET->{zoom=1f;frameX=0f;frameY=0f}
                Act.SHUTTER->{met=true;to(Moment.DEVELOP);sound("shutter")}
                Act.DECLINE->to(Moment.OFFER)
                else->Unit
            }
            Moment.PRINTS->if(a==Act.STAY){
                stand(21.98f,ECHO_Z+1.98f,Travel.WALK,-1.01f)
                to(Moment.BANK);tell("多站一会儿吧。",4.5f)
            }
            Moment.DEVELOP->Unit
            Moment.BANK->when(a){
                Act.GO->{
                    if(cruising){clearMotion();return}
                    cruising=true;stepping=0f
                    if(atDock){lastStop=pier;allowNext=false}
                }
                Act.BOOST->{
                    fast=!fast;sprintTime=0f
                    if(fast){
                        cruising=true;stepping=0f
                        if(atDock){lastStop=pier;allowNext=false}
                        sound("wind")
                    }
                }
                Act.STEER->{guided=!guided;if(guided){cruising=true;tell("循着河岸向前，到了栈桥会停下。")}}
                Act.LEFT,Act.RIGHT->{guided=false;yaw=wrap(yaw+(if(a==Act.RIGHT)1 else -1)*TURN/24f)}
                Act.BACK->{clearMotion();stepping=1.04f}
                Act.DIRECTION->{clearMotion();yaw=wrap(yaw+TURN/2f)}
                Act.BIKE->if(!aloft&&mode!=Travel.BOAT){
                    mode=if(mode==Travel.WALK)Travel.BIKE else Travel.WALK
                    previousMode=mode;easeOff();speed=speed.coerceAtMost(4.1f);sound("switch")
                }
                Act.OARS->row()
                Act.PORT->row(-1)
                Act.STARBOARD->row(1)
                Act.WINGS->{
                    val bridge=map.bridges.any{abs(z-it)<4.3f&&abs(x)<37f}
                    if(bridge){tell("先离开桥身，再展翼或收翼。");return}
                    flying=!flying;left=0f;right=0f;altitude=7f;turning=0f;easeOff();sound("wing")
                    tell(if(flying)"羽翼张开了。再点一次，便可降落。" else "慢慢落回午后。")
                }
                Act.ALT_UP->altitude=(altitude+1.5f).coerceAtMost(16f)
                Act.ALT_DOWN->altitude=(altitude-1.5f).coerceAtLeast(3.1f)
                Act.USE->action()
                else->Unit
            }
        }
    }
    private fun target():Sun? {
        if(echoReady){
            if(x<0&&!aloft&&!water)return Sun(-19f,1f,ECHO_Z)
            if(water&&!aloft)return Sun(9.8f,1f,ECHO_Z)
            return Sun(ECHO_X,1f,ECHO_Z)
        }
        var pick:Sun?=null
        var best=Float.MAX_VALUE
        for(o in map.seeds)if(!o.found){
            val angle=abs(wrap(atan2(o.x-x,z-o.z)-yaw))
            var d=hypot(o.x-x,o.z-z)+angle*7.3f+abs(o.y-elevation-.95f)*2f
            if(!aloft){
                if(o.y>3f||(abs(o.x)<16)!=(mode==Travel.BOAT))d+=320f
                if(!water&&o.x*x<0)d+=310f
            }
            if(d<best){best=d;pick=o}
        }
        return pick
    }
    fun hint():Hint{
        val o=target()?:return Hint("","日光已集齐，河还很长。",0)
        val angle=wrap(atan2(o.x-x,z-o.z)-yaw)
        val badge=listOf("↑","↗","→","↘","↓","↙","←","↖")[(8+(angle*8f/TURN).roundToInt())%8]
        val d=ceil(hypot(o.x-x,z-o.z)).toInt()
        val s=when{
            nearEcho -> "那个人，仿佛在哪儿见过。"
            met -> "沿着塞纳河"
            echoReady&&aloft->"到栈桥边收翼"
            echoReady&&x<0&& !water->"登船去对岸"
            echoReady&&water->"向红旗栈桥靠岸"
            echoReady->"岸边有人在等你"
            else->"拾起日光  $count / $NEED"
        }
        return Hint(if(nearEcho)"" else badge,s,if(nearEcho)0 else d)
    }
    private fun stroke(dt:Float,l:Boolean):Float{
        val t=if(l)left else right
        if(t==0f)return 0f
        val next=t+dt*(1.06f+.603f*pace)
        val step=if(next>=1f)0f else next
        if(l)left=step else right=step
        return if(next<.5f)sin(next*TURN)*rowImpulse else 0f
    }
    fun step(dt:Float){
        if(paused||dt<=0f)return
        time+=dt;timer+=dt
        if(moment==Moment.DEVELOP&&timer>2.3f){to(Moment.PRINTS);sound("paper")}
        if(moment!=Moment.BANK)return
        val boat=mode==Travel.BOAT;val ride=mode==Travel.BIKE
        val glide=flying||air>.001f
        air=(air+dt*(if(flying).67f else -.59f)).coerceIn(0f,1f)
        rush=mix(rush,if(fast&&cruising)1f else 0f,1f-exp(-dt*2.93f))
        val accelerating=fast&&cruising&&!slow
        val before=surge
        sprintTime=if(accelerating)min(5f,sprintTime+dt) else 0f
        val target=smooth((sprintTime-1.25f)/2.62f)
        surge=mix(surge,target,1f-exp(-dt*(if(accelerating)9.4f else 5.6f)))
        if(!accelerating&&surge<.001f)surge=0f
        if(before<.64f&&surge>=.64f)sound("wind")
        wingPhase=(wingPhase+dt*(.732f+.213f*pace+.129f*lift))%1f
        if(guided){
            val line=if(aloft)8f else if(boat)9.8f else 22f
            val tx=if(x<0f&&!water&&!aloft)-line else line
            val aim=atan2(tx-x,if(echoReady&&z<ECHO_Z-3f)-9f else 9f)
            yaw=wrap(yaw+wrap(aim-yaw).coerceIn(-dt*.54f,dt*.54f))
        }
        if(boat&&!glide&&stepping<=0f){
            if(cruising&&left==0f&&right==0f)row()
            val l=stroke(dt,true);val r=stroke(dt,false)
            speed+=dt*(l+r)*(if(slow)2.68f else 5.54f)*(1f+pace*1.29f+1.69f*lift)
            speed*=exp(-dt*(.56f+.064f*abs(speed)))
            speed=speed.coerceIn(-1.35f,(if(slow)2f else 4.48f)*(1f+.66f*pace+.67f*lift))
            // Match the two blades before applying torque. No cyclical
            // yaw on a double pull. Feather a single pull into and out of a turn.
            val requested=if(guided)0f else (l-r)*.65f
            turning=mix(turning,requested,1f-exp(-dt*(if(abs(requested)<.001f)12f else 7.3f)))
            if(abs(turning)<.0001f)turning=0f
            if(!guided)yaw=wrap(yaw+dt*turning)
        }else{
            val cap=if(glide)5.7f else if(ride)5f else 2.35f
            val wish=if(stepping>0f)-1.37f else if(cruising)cap*(if(slow).522f else 1f)*(1f+pace*(if(glide).61f else if(ride).73f else .76f)
                +lift*(if(glide)1.61f else if(ride)1.22f else 1.53f)) else 0f
            speed=mix(speed,wish,1f-exp(-dt*(if(glide)2.7f else 5.1f)))
        }
        if(abs(speed)<.001f)speed=0f
        stepping=(stepping-dt).coerceAtLeast(0f)
        val ox=x;val oz=z
        x+=sin(yaw)*dt*speed;z-=cos(yaw)*dt*speed
        val over=abs(x)>43f||z<UPSTREAM||z>DOWNSTREAM
        x=x.coerceIn(-43f,43f);z=z.coerceIn(UPSTREAM,DOWNSTREAM)
        if(over){clearMotion();if(time>=bump){tell("河弯到了，转身看看吧。");bump=time+3f}}
        if(!glide){
            if(boat)x=x.coerceIn(-13.9f,13.9f)
            else if(abs(x)<16.51f)x=if(ox<0f)-16.51f else 16.51f
        }
        if(flying&&abs(x)<35f){
            val clearance=map.bridges.minOf{abs(z-it)}
            if(clearance<16f)altitude=max(altitude,3.1f+3.9f*smooth((16f-clearance)/10f))
        }
        if(air>.001f&&air<.999f&&abs(x)<36f&&elevation in 2.1f..5.91f){
            for(j in map.bridges)if(abs(z-j)<3.7f){
                z=j+(if(oz<j)-3.73f else 3.73f)
                speed*=exp(-dt*5f)
            }
        }
        if(air<.57f){
            for(j in map.bridges)if(abs(z-j)<3.48f&&abs(x)<36f){
                val wall=5.25f+10.5f*round((x-5.25f)/10.5f)
                val margin=if(boat)1.81f else 1.16f
                if(abs(x-wall)<margin)x=wall+if(ox<wall)-margin else margin
            }
            if(!water)for(o in map.trees){
                val u=x-o.x;val v=z-o.z;val r=o.r+.36f
                if(abs(u)>r||abs(v)>r)continue
                val d=hypot(u,v)
                if(d<r){if(d<=.001f)x=o.x+r else {x=o.x+u*r/d;z=o.z+v*r/d}}
            }
        }
        if(!flying&&air<=.001f){
            if(water&&!boat){previousMode=mode;mode=Travel.BOAT;x=x.coerceIn(-14f,14f);speed*=.36f;sound("row")}
            else if(!water&&boat){mode=previousMode;speed*=.36f}
        }
        
        // A pier ends at |x|=12.08. Keep the bow clear while approaching it.
        if(mode==Travel.BOAT&&air<=.001f){
            val margin=smooth((8.0f-abs(z-pier))/5f)
            val bankLimit=mix(13.9f,10.42f,margin)
            x=x.coerceIn(-bankLimit,bankLimit)
        }
        x=x.coerceIn(-43f,43f);z=z.coerceIn(UPSTREAM,DOWNSTREAM)
        val travelled=hypot(x-ox,z-oz)
        distance+=travelled
        val v=travelled/dt
        cadence=if(mode==Travel.WALK&&!aloft&&v>.06f){
            // One cycle is two steps. A sprint lengthens the stride.
            val brisk=when {
                v<1.55f->v*.633f
                v<2.5f->.98115f+(v-1.55f)*.292f
                else->1.25855f+(v-2.5f)*.161f
            }
            min(2.03f,brisk)
        }else 0f
        gait=(gait+(if(speed<0f)-1 else 1)*cadence*dt)%1f
        if(mode==Travel.BIKE)pedalling=(pedalling+dt*min(1.94f,v*.179f))%1f
        for(o in map.seeds){
            if(o.found||abs(o.y-elevation-.95f)>2.04f||abs(o.z-z)>2.9f)continue
            if(hypot(o.x-x,o.z-z)<(if(glide)2.7f else 2.17f)){
                o.found=true;score+=o.worth;count++;sound("orb")
                if(count==NEED)tell("前面的栈桥旁，有个人背着和我一样的相机。",5.2f)
            }
        }
        if(lastStop.isNaN()||abs(lastStop-z)>10f)allowNext=true
        if(!glide&&cruising&&allowNext&&abs(z-pier)<2.0f&&atDock){
            lastStop=pier;allowNext=false;clearMotion()
            tell(when{nearEcho->"他朝我招了招手。";boat->"红旗在右手边。靠岸，还是继续划？";else->"有条小船。上船，或沿岸再走一段。"},5f)
        }
    }
    fun reset(){
        stand(22f,6f,Travel.WALK);to(Moment.BANK)
        previousMode=mode;time=0f;wingPhase=0f;gait=0f;pedalling=0f;distance=0f;count=0;score=0;met=false
        lastStop=Float.NaN;allowNext=true;salute=-1;greetingUntil=0f;bump=0f
        map.seeds.forEach{it.found=false};visited.clear()
        zoom=1f;frameX=0f;frameY=0f
    }
    fun save()=listOf("2",moment.name,mode.name,x,z,yaw,score,met,previousMode.name,
        map.seeds.joinToString(""){if(it.found)"1" else "0"},visited.joinToString(","),
        zoom,frameX,frameY,air,flying,altitude,slow,closeView).joinToString("|")
    fun restore(serial:String?):Boolean{
        if(serial.isNullOrEmpty())return false
        return try{
            val v=serial.split('|')
            require(v.size==19&&v[0]=="2"&&v[9].length==map.seeds.size)
            reset()
            moment=Moment.valueOf(v[1]);mode=Travel.valueOf(v[2]);x=v[3].toFloat();z=v[4].toFloat()
            require(abs(x)<=45&&z in UPSTREAM-1f..DOWNSTREAM+1f)
            yaw=v[5].toFloat().also{require(it.isFinite())};score=v[6].toInt();met=v[7].toBoolean()
            previousMode=Travel.valueOf(v[8])
            map.seeds.forEachIndexed{i,o->o.found=v[9][i]=='1';if(o.found)count++}
            require(score>=10*count&&score<10000)
            v[10].split(',').mapNotNull{it.toIntOrNull()}.forEach{visited.add(it)}
            zoom=v[11].toFloat();frameX=v[12].toFloat();frameY=v[13].toFloat();air=v[14].toFloat()
            flying=v[15].toBoolean();altitude=v[16].toFloat();slow=v[17].toBoolean();closeView=v[18].toBoolean()
            require(zoom in .8f..1.65f&&abs(frameX)<2f&&abs(frameY)<1f&&air in 0f..1f&&altitude in 3f..16f)
            lastStop=pier;allowNext=!atDock
            if(moment==Moment.DEVELOP)moment=Moment.PRINTS
            true
        }catch(e:Exception){reset();false}
    }
}
