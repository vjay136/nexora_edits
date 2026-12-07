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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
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
    "Smoke"->"vec2 p=uv*vec2(5.,3.)+vec2(t*.12,-t*.25);float sw=sin(p.y*3.+sin(p.x*2.+t*.3));float n=.5+.5*sin(p.x*3.+sw*2.+sin(p.y*4.));v=mix(c,vec3(.50,.49,.54),smoothstep(.38,.95,n)*(.15+.45*r));"
    "Fire overlay"->"float noise=sin(uv.x*22.+t*3.)*.07+sin(uv.x*47.-t*4.)*.035;float flame=1.-smoothstep(0.,.16+.42*r+noise,uv.y);v=mix(c,mix(vec3(1.,.16,.015),vec3(1.,.87,.16),flame),flame*.93);"
    "Particle drift"->"vec2 g=uv*(9.+15.*r)+vec2(.3*t,-t*.7);vec2 center=.2+.6*vec2(hash(floor(g)),hash(floor(g)+18.));float particle=1.-smoothstep(.015,.12,length(fract(g)-center));v=c+particle*vec3(.62,.81,1.);"
    "Confetti"->"vec2 g=uv*vec2(13.,8.)+vec2(sin(uv.y*3.+t)*.5,t*1.3);float id=hash(floor(g));vec2 p=fract(g)-.5;float a=id*6.+t;vec2 rot=mat2(cos(a),sin(a),-sin(a),cos(a))*p;float chip=(1.-smoothstep(.04,.06,abs(rot.x)))*(1.-smoothstep(.07,.10+.1*r,abs(rot.y)));v=mix(c,.5+.45*cos(vec3(0.,2.,4.)+id*7.),chip);"
    "Stars"->"vec2 g=uv*10.+vec2(t*.1,-t*.35);vec2 p=fract(g)-.5;float shape=.11+.065*cos(5.*atan(p.y,p.x));float star=1.-smoothstep(shape,shape+.015,length(p));v=mix(c,vec3(1.,.91,.65),star*step(.55,hash(floor(g)))*(.3+.7*r));"
    "Hearts"->"vec2 g=uv*9.+vec2(t*.13,-t*.4);vec2 p=(fract(g)-.5)*5.;p.y-=.12;float h=dot(p,p)-.35;float shape=h*h*h-p.x*p.x*p.y*p.y*p.y;float heart=1.-smoothstep(0.,.02,shape);v=mix(c,vec3(1.,.31,.49),heart*step(.47,hash(floor(g)))*(.25+.75*r));"
    "Cinematic glow"->"vec2 d=stepPx*(3.+r*18.);vec3 b=src(uv+d)+src(uv-d)+src(uv+vec2(d.x,-d.y))+src(uv-d*vec2(1.,-1.));v=c+max(b*.25-.32,0.)*vec3(.78,.58,.39);"
    "Studio lighting"->"float key=exp(-dot(uv-vec2(.27,.76),uv-vec2(.27,.76))*5.);float fill=exp(-dot(uv-vec2(.84,.38),uv-vec2(.84,.38))*8.);v=c*(.68+(.55*key+.26*fill)*(.5+r));"
    "Light beams"->"float x=uv.x+.52*uv.y;float bars=pow(.5+.5*cos(x*28.+t*.65),12.);v=c+vec3(.94,.86,.69)*bars*(.16+.4*r)*uv.y;"
    "God rays"->"vec2 dir=(vec2(.25,.92)-uv)*(.025+.075*r);vec3 rays=vec3(0.);float weight=1.;for(int i=1;i<13;i++){vec3 s=src(uv+dir*float(i));rays+=s*smoothstep(.55,.9,luma(s))*weight;weight*=.88;}v=c+rays*.13;"
    "Light streaks"->"vec2 d=vec2(stepPx.x*(4.+24.*r),0.);vec3 streak=vec3(0.);for(int i=-6;i<=6;i++){vec3 s=src(uv+d*float(i));streak+=s*smoothstep(.65,.95,luma(s))/(1.+abs(float(i)));}v=c+streak*vec3(.14,.24,.36);"
    "Backlight"->"float halo=exp(-dot(uv-vec2(.5,.72),uv-vec2(.5,.72))*7.);v=c+vec3(1.,.82,.61)*halo*(.1+.45*r)*(1.-.45*luma(c));"
    else->error("Unknown video effect")
}

@Composable
internal fun ClipEffectStack(stack:List<StudioEffect>,save:(List<StudioEffect>)->Unit){
    var open by remember {mutableStateOf(false)}
    OutlinedButton({open=!open}){Text(if(open)"Close effect stack" else "Effect stack")}
    if(!open)return
    var adding by remember {mutableStateOf(false)}
    OutlinedButton({adding=true},enabled=stack.size<8,modifier=Modifier.fillMaxWidth()){Text("Add effect")}
    if(adding) {
        var search by remember {mutableStateOf("")}
        val prefs=studioPrefs(LocalContext.current)
        var favorites by remember {mutableStateOf(prefs.getStringSet("favorite-video-effects",emptySet()).orEmpty().toSet())}
        var starred by remember {mutableStateOf(false)}
        AlertDialog(onDismissRequest={adding=false},title={Text("Effects library")},text={
            Column {
                OutlinedTextField(search,{search=it},Modifier.fillMaxWidth(),label={Text("Find an effect")},singleLine=true)
                FilterChip(starred,{starred=!starred},{Text("Favorites")})
                val matches=StudioEffect.names.filter {it.contains(search,true) && (!starred || it in favorites)}
                if(matches.isEmpty())Text("No matching effects")
                LazyColumn(Modifier.fillMaxWidth().heightIn(max=330.dp)) {
                    items(matches,key={it}) {name->
                        Row(Modifier.fillMaxWidth()) {
                            TextButton({save(stack+StudioEffect(name));adding=false},Modifier.weight(1f).heightIn(min=48.dp)){Text(name)}
                            TextButton({
                                favorites=if(name in favorites) favorites-name else favorites+name
                                prefs.edit().putStringSet("favorite-video-effects",favorites).apply()
                            },Modifier.widthIn(min=48.dp)){Text(if(name in favorites)"★" else "☆",modifier=Modifier.semantics {contentDescription="Favorite $name"})}
                        }
                    }
                }
            }
        },confirmButton={TextButton({adding=false}){Text("Done")}})
    }
    stack.forEachIndexed {i,fx->
        fun replace(v:StudioEffect)=save(stack.toMutableList().apply{set(i,v)})
        Text("${i+1} · ${fx.name}")
        LayerSlider("Strength",fx.amount,0f..1f){replace(fx.copy(amount=it))}
        LayerSlider("Radius",fx.radius,0f..1f){replace(fx.copy(radius=it))}
        WrapActions {
            FilterChip(fx.enabled,{replace(fx.copy(enabled=!fx.enabled))},{Text("Enabled")})
            TextButton({save(stack.toMutableList().apply{add(i-1,removeAt(i))})},enabled=i>0){Text("Move earlier")}
            TextButton({save(stack.filterIndexed{index,_->index!=i})}){Text("Remove")}
        }
    }
}
