@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.nexora.edits

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.compose.runtime.*
import androidx.compose.material3.*
import com.nexora.editing.StudioEffect

internal class StudioShader(private val fx:StudioEffect):GlEffect{
    override fun toGlShaderProgram(context:Context,useHdr:Boolean)=object:BaseGlShaderProgram(useHdr,1){
        private val body=fragment(fx.name)
        private val animated=Regex("\\bt\\b").containsMatchIn(body)
        private val shader=GlProgram(
            "attribute vec4 p; varying vec2 uv; void main(){ gl_Position=p; uv=p.xy*.5+.5; }",
            """precision highp float;
            uniform sampler2D tex; uniform float mixLevel; uniform float r; uniform vec2 stepPx; uniform float t;
            varying vec2 uv;
            vec3 src(vec2 q){return texture2D(tex,clamp(q,0.0,1.0)).rgb;}
            float luma(vec3 c){return dot(c,vec3(.2126,.7152,.0722));}
            float hash(vec2 p){return fract(sin(dot(p,vec2(12.9898,78.233)))*43758.5453);}
            void main(){ vec4 original=texture2D(tex,uv);vec3 c=original.rgb;vec3 v=c;vec2 q=uv-.5;
            $body
            gl_FragColor=vec4(mix(c,max(v,vec3(0.)),mixLevel),original.a); }"""
        )
        private var w=1
        private var h=1
        private var first=Long.MIN_VALUE
        init {shader.setBufferAttribute("p",floatArrayOf(-1f,-1f,0f,1f,1f,-1f,0f,1f,-1f,1f,0f,1f,1f,1f,0f,1f),4)}
        override fun configure(inputWidth:Int,inputHeight:Int):Size {w=inputWidth;h=inputHeight;return Size(w,h)}
        override fun drawFrame(inputTexId:Int,presentationTimeUs:Long){
            try{
                if(first==Long.MIN_VALUE)first=presentationTimeUs
                shader.use()
                shader.setSamplerTexIdUniform("tex",inputTexId,0)
                shader.setFloatUniform("mixLevel",fx.amount)
                shader.setFloatUniform("r",fx.radius)
                if("stepPx" in body)shader.setFloatsUniform("stepPx",floatArrayOf(1f/w,1f/h))
                if(animated)shader.setFloatUniform("t",((presentationTimeUs-first)%100000000L)/1000000f)
                shader.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4)
                GlUtil.checkGlError()
            }catch(e:Exception){throw VideoFrameProcessingException(e,presentationTimeUs)}
        }
        override fun release(){try{super.release()}finally{shader.delete()}}
    }
}

private fun fragment(name:String):String=when(name){
    "Sharpen"->"vec2 d=stepPx*(1.+3.*r);v=5.*c-src(uv+vec2(d.x,0.))-src(uv-vec2(d.x,0.))-src(uv+vec2(0.,d.y))-src(uv-vec2(0.,d.y));"
    "Edge detection","Sketch"->"vec2 d=stepPx*(1.+3.*r);float e=clamp(length(vec2(luma(src(uv+d))-luma(src(uv-d)),luma(src(uv+vec2(d.x,-d.y)))-luma(src(uv+vec2(-d.x,d.y)))))*3.,0.,1.);v=vec3("+ (if(name=="Sketch") "1.-e" else "e") +");"
    "Emboss"->"vec2 d=stepPx*(1.+4.*r);v=vec3(.5+2.*(luma(src(uv+d))-luma(src(uv-d))));"
    "Pixelation"->"vec2 d=stepPx*(2.+r*60.);v=src((floor(uv/d)+.5)*d);"
    "Posterisation"->"float levels=3.+floor(12.*(1.-r));v=floor(c*levels+.5)/levels;"
    "Halftone"->"vec2 d=stepPx*(3.+r*20.);vec2 g=fract(uv/d)-.5;float a=luma(src((floor(uv/d)+.5)*d));v=vec3(1.-smoothstep(-.01,.01,length(g)-sqrt(max(0.,a))*.65));"
    "Film grain"->"v=c+vec3((hash(floor(uv/stepPx)+floor(t*24.))-.5)*(.05+.45*r));"
    "Old film"->"float y=luma(c);v=vec3(1.16,.98,.70)*y+(hash(uv*1000.+floor(t*18.))-.5)*r*.25;"
    "RGB split"->"vec2 d=vec2((1.+r*15.)*stepPx.x,0.);v=vec3(src(uv+d).r,c.g,src(uv-d).b);"
    "VHS"->"float j=sin(uv.y*75.+t*5.)*(.001+.005*r);v=src(uv+vec2(j,0.))*(.88+.12*cos(uv.y/stepPx.y*3.14));"
    "Glitch"->"float band=hash(vec2(floor(uv.y*23.),floor(t*8.)));v=src(uv+vec2(step(.76,band)*(band-.5)*r*.26,0.));"
    "Mirror"->"float axis=.2+.6*r;v=src(vec2(axis-abs(uv.x-axis),uv.y));"
    "Kaleidoscope"->"float k=6.283185/(3.+floor(r*9.));float a=abs(mod(atan(q.y,q.x)+k*.5,k)-k*.5);v=src(.5+length(q)*vec2(cos(a),sin(a)));"
    "Wave distortion"->"v=src(uv+vec2(sin(uv.y*23.+t*2.),cos(uv.x*13.+t))*(.002+r*.025));"
    "Ripple"->"v=src(uv+q*sin(length(q)*65.-t*4.)*(.01+r*.08));"
    "Lens distortion"->"v=src(.5+q*(1.+(.1+r)*dot(q,q)));"
    "Zoom blur","Motion blur","Radial blur"->"v=vec3(0.);for(int i=0;i<9;i++){float f=float(i)/8.-.5;"+when(name){
        "Zoom blur"->"v+=src(uv+q*f*(.03+r*.4));"
        "Motion blur"->"v+=src(uv+vec2(f*(.01+r*.10),0.));"
        else->"float a=f*(.03+r*.35);v+=src(.5+mat2(cos(a),-sin(a),sin(a),cos(a))*q);"
    }+"}v/=9.;"
    "Glow","Bloom"->"vec2 d=stepPx*(2.+r*22.);vec3 b=vec3(0.);for(int i=0;i<8;i++){float a=float(i)*.7854;vec3 s=src(uv+d*vec2(cos(a),sin(a)));b+=s*"+(if(name=="Bloom")"smoothstep(.45,.85,luma(s))" else "1.")+";}v=c+b*.1;"
    "Vignette"->"v=c*(1.-smoothstep(.18+.16*(1.-r),.72,length(q))*.9);"
    "Light leak"->"float x=exp(-abs(uv.x-.1-.09*sin(t*.7))*(4.+8.*(1.-r)));v=c+vec3(1.,.22,.05)*x*.6;"
    "Spotlight"->"v=c*(.32+.9*(1.-smoothstep(.05,.18+.58*r,length(q))));"
    "Golden hour"->"v=c*vec3(1.1+r*.25,1.02,.88-.18*r)+vec3(.04,.015,0.);"
    "Blue hour"->"v=c*vec3(.73-.12*r,.9,1.12+.26*r)+vec3(0.,.008,.028);"
    "Light sweep"->"v=c+vec3(.85,.88,1.)*(1.-smoothstep(0.,.02+.12*r,abs(uv.x+.2*uv.y-mod(t*.3,1.6)+.2)))*.65;"
    "Flash"->"v=c+vec3(pow(max(0.,cos(t*5.)),18.)*(.2+.8*r));"
    "Dust and scratches"->"float scratch=step(.99,hash(vec2(floor(uv.x*400.),floor(t*9.))));v=c+vec3(scratch*(.08+.4*r));"
    "Rain"->"vec2 g=uv*vec2(100.,22.)+vec2(uv.y*12.,t*12.);float drop=step(.89,hash(floor(g)))*(1.-smoothstep(.01,.09,abs(fract(g.x)-.5)))*fract(g.y);v=c+vec3(.55,.72,.95)*drop*(.2+.7*r);"
    "Snow","Bokeh"->"vec2 g=uv*"+(if(name=="Snow")"22." else "7.")+"+vec2(t*.22,t*.7);vec2 p=fract(g)-vec2(hash(floor(g)),.5);float b=1.-smoothstep(.02,.05+r*.22,length(p));v=c+vec3(b*.6);"
    else->error("Unknown video effect")
}

@Composable
internal fun ClipEffectStack(stack:List<StudioEffect>,save:(List<StudioEffect>)->Unit){
    var open by remember {mutableStateOf(false)}
    OutlinedButton({open=!open}){Text(if(open)"Close effect stack" else "Effect stack")}
    if(!open)return
    var search by remember {mutableStateOf("")}
    OutlinedTextField(search,{search=it},label={Text("Find an effect")},singleLine=true)
    EditorActions {StudioEffect.names.filter {it.contains(search,true)}.forEach {name->
        TextButton({save(stack+StudioEffect(name))},enabled=stack.size<8){Text(name)}
    }}
    stack.forEachIndexed {i,fx->
        fun replace(v:StudioEffect)=save(stack.toMutableList().apply{set(i,v)})
        Text("${i+1} · ${fx.name}")
        LayerSlider("Strength",fx.amount,0f..1f){replace(fx.copy(amount=it))}
        LayerSlider("Radius",fx.radius,0f..1f){replace(fx.copy(radius=it))}
        EditorActions {
            FilterChip(fx.enabled,{replace(fx.copy(enabled=!fx.enabled))},{Text("Enabled")})
            TextButton({save(stack.toMutableList().apply{add(i-1,removeAt(i))})},enabled=i>0){Text("Move earlier")}
            TextButton({save(stack.filterIndexed{index,_->index!=i})}){Text("Remove")}
        }
    }
}
