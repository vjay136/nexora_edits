package com.nexora.edits

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.icu.text.BreakIterator
import com.nexora.editing.MotionLayer
import kotlin.math.*

/** Text entrances share the renderer used by the on-device preview and streamed GIF frames. */
internal fun drawMotionTitle(canvas:Canvas,layer:MotionLayer,time:Int,unit:Float,source:Paint) {
    val mode=layer.titleEffect
    val elapsed=time-layer.titleDelay
    if(mode!="Still" && elapsed<0) return
    val progress=(elapsed.toFloat()/layer.titleDuration).coerceIn(0f,1f)
    val remaining=1f-progress
    val paint=Paint(source).apply {
        typeface=Typeface.DEFAULT_BOLD
        textSize=unit*.12f
        textAlign=Paint.Align.LEFT
    }
    val lines=layer.text.lines()
    val spacing=paint.textSize*1.18f
    val maxWidth=lines.maxOfOrNull {paint.measureText(it)} ?: 0f
    val alpha=paint.alpha
    when(mode) {
        "Fade" -> paint.alpha=(progress*alpha).roundToInt()
        "Slide" -> canvas.translate(-remaining*unit*.45f,0f)
        "Zoom" -> canvas.scale(.1f+.9f*progress,.1f+.9f*progress)
        "Pop","Elastic" -> {
            val scale=if(mode=="Elastic") (1f-remaining*remaining*cos(progress*PI.toFloat()*4f)) else (1f-remaining*remaining*cos(progress*PI.toFloat()*2f))
            canvas.scale(scale,scale)
        }
        "Bounce" -> canvas.translate(0f,-abs(sin(remaining*PI.toFloat()*2.5f))*remaining*unit*.35f)
        "Wipe" -> canvas.clipRect(-maxWidth/2-1,-spacing*lines.size,maxWidth*(progress-.5f)+1,spacing*lines.size)
        "Neon flicker" -> {
            val intensity=if(progress==1f) 1f else (.3f+.7f*abs(cos(progress*33f)))
            paint.alpha=(intensity*alpha).roundToInt()
            paint.setShadowLayer(unit*.025f,0f,0f,layer.color)
        }
        "Glitch" -> canvas.translate(sin(floor(progress*18f)*13f)*remaining*unit*.08f,0f)
    }
    var offset=0
    val revealEnd=when(mode) {
        "Typewriter" -> {
            val iterator=BreakIterator.getCharacterInstance().apply {setText(layer.text)}
            if(progress==1f) layer.text.length else iterator.preceding((layer.text.length*progress).toInt()+1).coerceAtLeast(0)
        }
        "Word by word" -> {
            val words=Regex("\\S+").findAll(layer.text).toList()
            val count=(progress*words.size).toInt()
            if(count==0) 0 else words[count-1].range.last+1
        }
        else -> layer.text.length
    }
    lines.forEachIndexed {index,line->
        val width=paint.measureText(line)
        val x=-width/2
        val baseline=(index-(lines.size-1)/2f)*spacing-(paint.ascent()+paint.descent())/2
        val count=(revealEnd-offset).coerceIn(0,line.length)
        val y=if(mode=="Wave") baseline+remaining*sin(progress*12f+index*.7f)*spacing*.4f else baseline
        if(mode=="Glitch" && progress<1f) {
            val ghost=Paint(paint).apply {color=Color.CYAN;this.alpha=(alpha*remaining*.65f).toInt()}
            canvas.drawText(line,x+remaining*unit*.04f,y,ghost)
        }
        canvas.drawText(line,0,count,x,y,paint)
        if(mode=="Karaoke") {
            val save=canvas.save()
            canvas.clipRect(x,y+paint.ascent(),x+width*progress,y+paint.descent())
            val ink=Paint(paint).apply { color=if(Color.luminance(layer.color)>.5f) Color.rgb(27,174,157) else Color.YELLOW;this.alpha=alpha }
            canvas.drawText(line,x,y,ink)
            canvas.restoreToCount(save)
        }
        offset+=line.length+1
    }
}
