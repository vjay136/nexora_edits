package com.nexora.editing
import kotlin.test.*
class AudioChannelStripTest {
    @Test fun delayedImpulseHonorsExactSampleIntervalAndCeiling(){
        val strip=AudioChannelStrip(AudioRack(echoMs=10,echoMix=.5f,ceilingDb=-6f),8000,1)
        val frame=floatArrayOf(1f)
        strip.process(frame);assertTrue(frame[0] in .50f..0.502f)
        repeat(79){frame[0]=0f;strip.process(frame);assertEquals(0f,frame[0])}
        strip.process(frame);assertEquals(.5f,frame[0],.001f)
    }
    @Test fun linkedCompressorPreservesStereoImage(){
        val strip=AudioChannelStrip(AudioRack(thresholdDb=-20f,ratio=10f),48000,2)
        val frame=floatArrayOf(.8f,.4f)
        strip.process(frame);assertTrue(frame[0]<.2f);assertEquals(2f,frame[0]/frame[1],.001f)
    }
    @Test fun reverbCreatesMultipleDelayedReflectionsAndNoiseGateSuppressesQuietInput(){
        val room=AudioChannelStrip(AudioRack(roomMix=.6f),8000,1)
        val frame=floatArrayOf(.8f)
        room.process(frame)
        val response=FloatArray(400)
        for(i in 1 until response.size){frame[0]=0f;room.process(frame);response[i]=frame[0]}
        for(time in listOf(31,37,43))assertTrue(response[time*8]>.1f)
        val gate=AudioChannelStrip(AudioRack(gateDb=-40f),8000,1)
        repeat(1000){frame[0]=.001f;gate.process(frame)}
        assertEquals(0f,frame[0],.0001f)
        repeat(1000){frame[0]=.2f;gate.process(frame)}
        assertEquals(.2f,frame[0],.001f)
    }
}
