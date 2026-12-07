package com.nexora.editing

import kotlin.math.*

data class AudioRack(val bassDb:Float=0f,val trebleDb:Float=0f,val thresholdDb:Float=0f,
    val ratio:Float=1f,val echoMs:Int=0,val echoMix:Float=0f,val ceilingDb:Float=0f,
    val roomMix:Float=0f,val gateDb:Float=-90f,val pitchSemitones:Float=0f) {
    init {require(bassDb in -12f..12f && trebleDb in -12f..12f && thresholdDb in -48f..0f &&
        ratio in 1f..12f && echoMs in 0..1000 && echoMix in 0f..0.8f && ceilingDb in -18f..0f &&
        roomMix in 0f..0.8f && gateDb in -90f..-18f && pitchSemitones in -12f..12f)}
}

/** Two first-order crossover bands, a linked peak compressor, a feedback delay, and a peak ceiling. */
class AudioChannelStrip(private val rack:AudioRack,rate:Int,private val channels:Int) {
    init{require(rate in 8000..384000 && channels in 1..16)}
    private val low=FloatArray(channels)
    private val highLowPass=FloatArray(channels)
    private val lowCoefficient=(1-exp(-2*Math.PI*200/rate)).toFloat()
    private val highCoefficient=(1-exp(-2*Math.PI*3200/rate)).toFloat()
    private val bass=(10.0.pow(rack.bassDb/20.0)-1).toFloat()
    private val treble=(10.0.pow(rack.trebleDb/20.0)-1).toFloat()
    private val ceiling=10.0.pow(rack.ceilingDb/20.0).toFloat()
    private val threshold=10.0.pow(rack.thresholdDb/20.0).toFloat()
    private val release=exp(-1.0/(rate*.080)).toFloat()
    private val delay=if(rack.echoMix>0f && rack.echoMs>0)FloatArray((rack.echoMs*rate/1000).coerceAtLeast(1)*channels) else FloatArray(0)
    private var offset=0
    private var gain=1f
    private val room=if(rack.roomMix>0f) listOf(31,37,43).map {FloatArray(rate*it/1000*channels)} else emptyList()
    private val positions=IntArray(room.size)
    private val floor=10.0.pow(rack.gateDb/20.0).toFloat()
    private var gate=if(rack.gateDb<=-90f)1f else 0f
    private val attack=exp(-1.0/(rate*.002)).toFloat()

    fun process(frame:FloatArray) {
        var peak=0f
        for(ch in 0 until channels){
            val input=frame[ch]
            low[ch]+=lowCoefficient*(input-low[ch])
            highLowPass[ch]+=highCoefficient*(input-highLowPass[ch])
            frame[ch]=input+bass*low[ch]+treble*(input-highLowPass[ch])
            peak=max(peak,abs(frame[ch]))
        }
        val target=if(peak>threshold && rack.ratio>1f)(peak/threshold).pow(1f/rack.ratio-1f) else 1f
        gain=if(target<gain)target else target+(gain-target)*release
        if(rack.gateDb> -90f)gate=if(peak>=floor) 1f+(gate-1f)*attack else gate*release
        for(ch in 0 until channels){
            var sample=frame[ch]*gain*gate
            if(room.isNotEmpty()){
                var reflections=0f
                for(i in room.indices){
                    val line=room[i];val at=positions[i]+ch;val delayed=line[at]
                    reflections+=delayed
                    line[at]=(sample+delayed*(.58f-i*.05f)).coerceIn(-1f,1f)
                }
                sample+=reflections*(rack.roomMix/3)
            }
            if(delay.isNotEmpty()){
                val echo=delay[offset+ch]
                delay[offset+ch]=(sample+echo*.35f).coerceIn(-1f,1f)
                sample+=echo*rack.echoMix
            }
            frame[ch]=sample.coerceIn(-ceiling,ceiling)
        }
        if(delay.isNotEmpty())offset=(offset+channels)%delay.size
        for(i in room.indices)positions[i]=(positions[i]+channels)%room[i].size
    }
}
