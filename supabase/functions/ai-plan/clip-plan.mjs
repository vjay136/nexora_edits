import { Failure } from "./logic.mjs"

const bounds={speed:[0.1,10],gain:[0,2],brightness:[-1,1],saturation:[0,2],contrast:[-1,1]}
const choices={look:["Original","Negative","Soft focus","Warm","Cool"],titleAnimation:["Still","Fade","Slide","Zoom"]}
export function validateClipPlan(value) {
  if(!value || !Array.isArray(value.operations) || value.operations.length>8) throw new Failure(422,"Invalid clip plan")
  const unsupported=value.unsupported ?? []
  if(!Array.isArray(unsupported)||unsupported.length>8||unsupported.some(x=>typeof x!=="string"||x.length>150)) throw new Failure(422,"Invalid operation description")
  const operations=value.operations.map(op=>{
    if(!op||typeof op.type!=="string") throw new Failure(422,"Invalid edit")
    const {type,value}=op
    if(Object.hasOwn(bounds,type)){
      const [min,max]=bounds[type]
      if(!Number.isFinite(value)||value<min||value>max) throw new Failure(422,"Edit value outside supported range")
    }else if(Object.hasOwn(choices,type)){
      if(!choices[type].includes(value)) throw new Failure(422,"Unsupported edit setting")
    }else if(type==="title"){
      if(typeof value!=="string"||value.length>80)throw new Failure(422,"Title exceeds 80 characters")
    }else if(type==="mute"){
      if(typeof value!=="boolean")throw new Failure(422,"Invalid mute setting")
    }else throw new Failure(422,"Unsupported clip operation")
    return {type,value}
  })
  if(!operations.length && !unsupported.length)throw new Failure(422,"No edits proposed")
  return {operations,unsupported}
}
export async function clipPlan(input,credentials,reserve,provider){
  if(typeof input?.prompt!=="string"||!input.prompt.trim()||input.prompt.length>1500||!Number.isFinite(input.durationMs)||input.durationMs<1||input.durationMs>86400000)throw new Failure(400,"Enter an editing instruction for a selected clip")
  const cfg=await credentials()
  if(!cfg)throw new Failure(409,"The studio assistant needs a configured reasoning provider.")
  await reserve()
  const answer=await provider(cfg.model+":generateContent",cfg.key,{
    systemInstruction:{parts:[{text:'Produce JSON {"operations":[{"type":"...","value":...}],"unsupported":[]}. Each operation applies to the selected clip. Numeric ranges '+JSON.stringify(bounds)+'. Choices '+JSON.stringify(choices)+'. Also support title (string, 80 characters) and mute (boolean). List unsupported requests briefly. Never invent media observations. At most 8 operations.'}]},
    contents:[{role:"user",parts:[{text:JSON.stringify({instruction:input.prompt,durationMs:input.durationMs,hasAudio:input.hasAudio===true})}]}],
    generationConfig:{responseMimeType:"application/json",maxOutputTokens:850}
  })
  let result
  try{result=JSON.parse(answer.candidates[0].content.parts.map(p=>p.text||"").join(""))}catch{throw new Failure(422,"The assistant returned an unreadable clip plan")}
  return validateClipPlan(result)
}
