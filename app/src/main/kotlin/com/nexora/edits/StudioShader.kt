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
    "Gaussian blur"->"vec2 d=stepPx*(1.+r*9.);v=c*.25+(src(uv+vec2(d.x,0.))+src(uv-vec2(d.x,0.))+src(uv+vec2(0.,d.y))+src(uv-vec2(0.,d.y)))*.125+(src(uv+d)+src(uv-d)+src(uv+vec2(d.x,-d.y))+src(uv+vec2(-d.x,d.y)))*.0625;"
    "Directional blur"->"v=vec3(0.);vec2 d=vec2(cos(r*3.14159),sin(r*3.14159))*stepPx*4.;for(int i=0;i<9;i++){v+=src(uv+(float(i)-4.)*d);}v/=9.;"
    "Lens flare"->"vec2 p=uv-vec2(.2+.2*sin(t*.5),.75);float halo=exp(-abs(length(p)-.18)*(24.+30.*r));float core=.004/(.002+dot(p,p));v=c+vec3(1.,.75,.43)*(halo*.3+core)*(.3+r);"
    "Light rays"->"vec2 p=uv-vec2(.2,.9);float beams=pow(.5+.5*cos(atan(p.y,p.x)*18.+sin(t*.45)),8.);v=c+vec3(1.,.89,.68)*beams*exp(-length(p)*2.)*(.2+r);"
    "Chromatic aberration"->"vec2 d=q*dot(q,q)*(.01+.12*r);v=vec3(src(uv+d).r,c.g,src(uv-d).b);"
    "Noise"->"vec2 p=floor(uv/stepPx)+floor(t*24.);v=c+(vec3(hash(p),hash(p+19.),hash(p+37.))-.5)*r*.5;"
    "Mosaic"->"vec2 d=stepPx*(4.+50.*r);vec2 cell=floor(uv/d);vec2 f=fract(uv/d);v=src((cell+(f.x+f.y<1.?vec2(.33):vec2(.67)))*d);"
    "Cartoon"->"vec2 d=stepPx*(1.+r*3.);float edge=abs(luma(src(uv+d))-luma(src(uv-d)));v=floor(c*6.+.5)/6.*(1.-smoothstep(.04,.2,edge));"
    "Displacement"->"vec2 noise=vec2(luma(src(uv*.5+t*.01)),luma(src(1.-uv*.5)))-.5;v=src(uv+noise*(.01+.18*r));"
    "Warp"->"float a=(1.-smoothstep(0.,.7,length(q)))*r*3.;v=src(.5+mat2(cos(a),-sin(a),sin(a),cos(a))*q);"
    "Sparkles"->"vec2 g=uv*16.;vec2 p=abs(fract(g)-.5);float blink=pow(max(0.,sin(t*2.+hash(floor(g))*20.)),8.);float ray=exp(-min(p.x,p.y)*90.)*exp(-length(p)*8.);v=c+vec3(1.,.94,.74)*blink*ray*(.5+3.*r);"
    "Fog"->"vec2 p=uv*6.+vec2(t*.16,t*.06);vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);float n=mix(mix(hash(i),hash(i+vec2(1.,0.)),f.x),mix(hash(i+vec2(0.,1.)),hash(i+1.),f.x),f.y);v=mix(c,vec3(.82,.86,.89),n*(.15+.65*r));"
    "Soft glow"->"vec2 d=stepPx*(2.+r*9.);vec3 b=(src(uv+d)+src(uv-d)+src(uv+vec2(-d.x,d.y))+src(uv+vec2(d.x,-d.y)))*.25;v=1.-(1.-c)*(1.-b*.5);"
    "Neon glow"->"vec2 d=stepPx*(1.+r*4.);float e=clamp(length(src(uv+d)-src(uv-d))*2.,0.,1.);v=c*.45+e*vec3(.15,1.,.92);"
    "Sunset light"->"v=c*mix(vec3(.9,.67,.83),vec3(1.25,.84,.61),uv.y)+vec3(.21,.075,.015)*exp(-length(uv-vec2(.5,.4))*(2.+r*8.));"
    "Rim lighting"->"vec2 d=stepPx*(1.+5.*r);float e=max(0.,luma(src(uv-d))-luma(c));v=c+vec3(.65,.88,1.)*e*3.;"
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
