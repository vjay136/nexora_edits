package com.nexora.edits

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.content.Intent
import java.io.InputStream
import kotlin.math.max

internal data class MotionMedia(val bitmap: Bitmap? = null,val gif: Movie? = null) {
    fun draw(canvas: Canvas, time: Int, unit: Float, alpha: Int) {
        val w=bitmap?.width ?: requireNotNull(gif).width()
        val h=bitmap?.height ?: requireNotNull(gif).height()
        val factor=unit*.6f/max(w,h)
        canvas.scale(factor,factor)
        val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {this.alpha=alpha}
        if(bitmap!=null)canvas.drawBitmap(bitmap,null,RectF(-w/2f,-h/2f,w/2f,h/2f),paint)
        else requireNotNull(gif).apply {setTime(time % duration().coerceAtLeast(1));draw(canvas,-w/2f,-h/2f,paint)}
    }
}

internal fun loadMotionMedia(context: Context, location: String, kind: String): MotionMedia {
    val uri=Uri.parse(location)
    require(uri.scheme=="content") {"Select the source file again"}
    if(kind!="GIF")return MotionMedia(bitmap=decodePhoto(context,uri,768))
    fun read(): InputStream=requireNotNull(context.contentResolver.openInputStream(uri))
    // Read bounds and frame descriptors before passing the complete animation to the native decoder.
    val bytes=read().use {input ->
        val out=java.io.ByteArrayOutputStream()
        val chunk=ByteArray(16384)
        while(true){val n=input.read(chunk);if(n<0)break;require(out.size()+n<=8*1024*1024){"Choose a GIF under 8 MB"};out.write(chunk,0,n)}
        out.toByteArray()
    }
    validateGif(bytes)
    val movie=requireNotNull(Movie.decodeByteArray(bytes,0,bytes.size)) {"Unable to decode this GIF"}
    return MotionMedia(gif=movie)
}

private fun validateGif(bytes: ByteArray){
    require(bytes.size>=14 && String(bytes,0,3,Charsets.US_ASCII)=="GIF") {"Choose a GIF image"}
    var pos=6
    fun byte():Int {require(pos<bytes.size){"Incomplete GIF"};return bytes[pos++].toInt() and 255}
    fun word():Int=byte() or (byte() shl 8)
    fun skip(n:Int){require(n>=0 && n<=bytes.size-pos){"Incomplete GIF"};pos+=n}
    fun table(flags:Int){if(flags and 128!=0)skip(3*(2 shl (flags and 7)))}
    fun blocks(){while(true){val n=byte();if(n==0)return;skip(n)}}
    val w=word();val h=word()
    require(w>0 && h>0 && w.toLong()*h<=2_000_000){"GIF canvas exceeds 2 megapixels"}
    val global=byte();skip(2);table(global)
    var frames=0
    while(true)when(byte()){
        0x3b->{require(frames>0);return}
        0x21->{skip(1);blocks()}
        0x2c->{skip(4);val fw=word();val fh=word();require(fw<=w && fh<=h);frames++
            require(frames.toLong()*w*h<=48_000_000){"Use a smaller or shorter GIF"}
            table(byte());skip(1);blocks()}
        else->error("Invalid GIF block")
    }
}
