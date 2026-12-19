package studio.dimanche.returning

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class JourneyTest {
    private fun tour():Journey{
        val sun=mutableListOf<Sun>()
        for(i in 0..26) {
            val z=1f-10.5f*i
            sun.add(Sun(22f+sin(i*1.45f)*.72f,1.35f,z))
            if(i>=2)sun.add(Sun(9.7f+.7f*sin(i.toFloat()),.95f,z-6f))
            if(i%2!=0)sun.add(Sun(8f+.52f*cos(i.toFloat()),7.85f,z))
        }
        return Journey(MapData(floatArrayOf(-22f,-100f,-200f,-283f,30f),
            floatArrayOf(-77f,-169f,-302f,53f),sun,emptyList()))
    }
    private fun Journey.forSeconds(seconds:Int){repeat(60*seconds){step(1f/60)}}
    @Test fun firstVisitFromShoreToPrint(){
        val q=tour()
        with(q){
            act(Act.GO);forSeconds(16)
            assertTrue(atDock);assertFalse(cruising);assertTrue(count>=2)
            act(Act.USE);assertEquals(Travel.BOAT,mode)
            act(Act.GO);forSeconds(46)
            assertTrue(count>=6);assertEquals(-100f,pier,0f);assertTrue(atDock)
            act(Act.USE);assertTrue(nearEcho)
            act(Act.USE);assertEquals(Moment.OFFER,moment)
            act(Act.ACCEPT);assertEquals(Moment.CAMERA,moment)
            act(Act.CLOSER);adjust(.5f,-.2f);forSeconds(45)
            assertEquals(Moment.CAMERA,moment);assertFalse(met)
            act(Act.SHUTTER);assertEquals(Moment.DEVELOP,moment)
            forSeconds(3);assertEquals(Moment.PRINTS,moment)
            act(Act.STAY);assertEquals(Moment.BANK,moment);assertTrue(met);assertFalse(nearEcho)
            act(Act.RESET_TRIP);assertFalse(met);assertEquals(0,count);assertEquals(0,score)
        }
    }
    @Test fun restoreEveryChoiceAndCheckCamera(){
        val q=tour()
        q.act(Act.BIKE);q.act(Act.GO);q.forSeconds(7)
        val resumed=tour()
        assertTrue(resumed.restore(q.save()))
        assertEquals(q.count,resumed.count);assertEquals(q.mode,resumed.mode)
        assertEquals(q.z,resumed.z,.001f);assertFalse(resumed.cruising)
        val before=resumed.z
        resumed.act(Act.GO);resumed.suspend();resumed.forSeconds(5)
        assertEquals(before,resumed.z,.001f)
        assertFalse(resumed.restore("old-format"))
        assertEquals(0,resumed.score)
    }
    @Test fun pullAndLandOnEitherSide(){
        with(tour()){
            act(Act.RECALL);act(Act.USE);assertEquals(Travel.BOAT,mode)
            val start=z;act(Act.PORT);forSeconds(1);assertTrue(z<start);assertTrue(yaw>0)
            act(Act.WINGS);forSeconds(2);assertTrue(air>.98f)
            yaw=-TURN*.25f;act(Act.GO);forSeconds(7);act(Act.GO)
            assertTrue(x < -16);act(Act.WINGS);forSeconds(3);assertEquals(Travel.WALK,mode)
            assertTrue(abs(elevation-.35f)<.01f)
        }
    }
    @Test fun clockCanRunLongAndStateIsBounded(){
        with(tour()){
            val r=java.util.Random(382L);val acts=listOf(Act.GO,Act.BOOST,Act.LEFT,Act.RIGHT,Act.USE,Act.BACK,Act.STEER,Act.WINGS,Act.BIKE,Act.ACCEPT,Act.SHUTTER,Act.STAY)
            repeat(60*60*2){
                if(it%3==0)act(acts[r.nextInt(acts.size)])
                repeat(30){step(1f/60)}
                assertTrue(x in -44f..44f&&z in -305f..45f)
                assertTrue(speed.isFinite()&&yaw.isFinite()&&elevation.isFinite())
                assertEquals(map.seeds.count{it.found},count)
                if(it%120==0)assertTrue(tour().restore(save()))
            }
        }
    }
    @Test fun declineAndRevisit(){
        with(tour()){
            act(Act.BIKE);act(Act.GO);forSeconds(9);act(Act.GO);forSeconds(24)
            assertTrue(nearEcho);act(Act.USE);act(Act.DECLINE)
            assertTrue(nearEcho);act(Act.USE);act(Act.ACCEPT);act(Act.SHUTTER)
            val after=tour();assertTrue(after.restore(save()));assertEquals(Moment.PRINTS,after.moment);assertTrue(after.met)
        }
    }

    @Test fun accelerationChangesTravelAndViewWithoutLosingScore(){
        for(mode in Travel.entries)for(fly in listOf(false,true)){
            fun setUp()=tour().apply{
                if(mode==Travel.BOAT){act(Act.RECALL);act(Act.USE)}
                if(mode==Travel.BIKE)act(Act.BIKE)
                if(fly){act(Act.WINGS);forSeconds(2)}
            }
            val a=setUp();val b=setUp()
            a.act(Act.GO);b.act(Act.BOOST)
            a.forSeconds(3);b.forSeconds(3)
            assertTrue("Boost $mode $fly: ${b.distance} vs ${a.distance}",b.distance>a.distance*1.28f)
            assertTrue(b.cruising&&b.fast)
            val score=b.score;val z=b.z
            b.act(Act.VIEW);assertTrue(b.closeView)
            assertEquals(mode,b.mode);assertEquals(score,b.score);assertEquals(z,b.z,0f)
            val c=tour()
            assertTrue(c.restore(b.save()));assertTrue(c.closeView)
            assertFalse(c.cruising||c.fast)
            b.act(Act.BOOST);assertTrue(b.cruising&&!b.fast)
            b.forSeconds(2);assertTrue(b.rush<.01f)
            b.act(Act.STOP);assertEquals(0f,b.speed,0f);assertFalse(b.fast||b.cruising)
        }
    }
    @Test fun fastCruiseStopsAtBothPiers(){
        with(tour()){
            act(Act.BIKE);act(Act.BOOST);forSeconds(6)
            assertFalse(cruising||fast);assertTrue(atDock)
            act(Act.USE);assertEquals(Travel.BOAT,mode)
            act(Act.BOOST);forSeconds(30);assertTrue(atDock)
            assertFalse(cruising||fast);assertTrue(count>=6)
            act(Act.USE);assertTrue(nearEcho)
        }
    }

    @Test fun keepUmbrellasOutOfTheLens(){
        val q=SightLine(22f,-2f,0f,4.26f,-.58f)
        assertTrue(q.blocks(22.91f,1.5f,1.5f))
        assertFalse(q.blocks(22.91f,-4f,1.5f))
        assertFalse(q.blocks(25.5f,.1f,1.5f))
        assertFalse(q.blocks(22.58f,5.8f,1.5f))
        val reverse=SightLine(22f,-2f,TURN/2f,4.26f,-.58f)
        assertFalse(reverse.blocks(22.91f,1.5f,1.5f))
        assertTrue(reverse.blocks(21.71f,-4.13f,1.5f))
        assertFalse(SightLine(22f,-2f,0f,0f,0f).blocks(22.91f,1.5f,1.5f))
    }
    @Test fun crossingBridgeDuringTakeoff(){
        with(tour()){
            mode=Travel.BOAT;x=9.8f;z=-70f
            act(Act.WINGS);act(Act.BOOST)
            repeat(320){
                step(1f/60)
                assertFalse(abs(z+77f)<3.4f&&elevation in 2.11f..5.9f)
            }
            assertTrue(z< -86f)
        }
    }

    @Test fun keepGunwalesClearOfBothSidesOfTheJetty(){
        for(sign in listOf(-1f,1f))with(tour()){
            mode=Travel.BOAT;z=-88f;x=13.8f*sign
            act(Act.VIEW);act(Act.BOOST)
            forSeconds(10)
            assertTrue(atDock && closeView && abs(x)<=10.43f)
            assertFalse(cruising)
            act(Act.USE)
            assertEquals(Travel.WALK,mode)
            assertEquals(sign*22f,x,.001f)
        }
    }
    @Test fun sprintBuildsAfterASecondThenSettlesWithoutOvercrankingLegs(){
        for(fps in listOf(24,60,72,90,120)){
            val q=tour()
            q.x=35f
            q.act(Act.BOOST)
            repeat(fps){q.step(1f/fps)}
            assertTrue(q.surge<.001f)
            val initial=q.speed
            repeat(4*fps){
                q.step(1f/fps)
                assertTrue(q.cadence in 0f..2.031f)
            }
            assertTrue(q.speed>1.74f*initial)
            assertTrue(q.surge>.98f)
            q.act(Act.BOOST)
            repeat(2*fps){q.step(1f/fps)}
            assertTrue(q.surge<.001f && q.rush<.01f)
            assertEquals(2.35f,q.speed,.04f)
            q.act(Act.STOP);assertEquals(0f,q.cadence,0f)
        }
    }
    @Test fun doubleOarKeepsCourseAndSingleOarsAreMirrored(){
        fun rowing()=tour().apply{act(Act.RECALL);act(Act.USE)}
        val a=rowing();val b=rowing();val c=rowing()
        a.act(Act.PORT);b.act(Act.STARBOARD);c.act(Act.BOOST)
        repeat(600){
            for(q in listOf(a,b,c))q.step(1f/90)
            assertEquals(a.yaw,-b.yaw,.0001f)
            assertEquals(0f,c.yaw,.0001f)
            assertEquals(c.left,c.right,.0001f)
        }
        assertTrue(a.yaw>.10f && a.yaw<.26f)
        assertEquals(a.z,b.z,.001f)
        assertEquals(9.8f,c.x,.001f)
    }
    @Test fun fastFlightHasASelectableComfortLimit(){
        fun flight(first:Boolean,calm:Boolean):Journey=tour().apply{
            if(first)act(Act.VIEW)
            if(calm)act(Act.SLOW)
            act(Act.WINGS);act(Act.BOOST);forSeconds(5)
        }
        val normal=flight(false,false)
        val eyes=flight(true,false)
        val quiet=flight(true,true)
        assertTrue(normal.speed>17f&&normal.speed<19f)
        assertTrue(eyes.speed<normal.speed&&eyes.speed>10f)
        assertTrue(quiet.lift==0f&&quiet.speed<5f)
        normal.suspend();assertEquals(0f,normal.lift,0f)
        normal.act(Act.RESUME);normal.forSeconds(1);assertEquals(0f,normal.speed,0f)
    }
}
