import {Failure,boundedJSON} from "./logic.mjs"
import {comfyImage} from "./comfy.mjs"

export const freeModel="@cf/black-forest-labs/flux-1-schnell"
export const paidModels=["gemini-3.1-flash-lite-image","gemini-3.1-flash-image","gemini-2.5-flash-image","gemini-nano-banana-2.1"]
export const quotaMessage="Image generation quota exhausted. Try again after the next UTC reset."

export async function checkFreeAccount(account,key) {
  const res=await fetch("https://api.cloudflare.com/client/v4/accounts/"+account+"/subscriptions",
    {headers:{Authorization:"Bearer "+key},redirect:"error",signal:AbortSignal.timeout(10000)})
  if(!res.ok){await res.body?.cancel();throw new Failure(409,"Free image allocation could not be verified")}
  const data=await boundedJSON(res,262144)
  // Only use a dedicated account whose complete subscription list is empty or explicitly free.
  if(data.success!==true || !Array.isArray(data.result) || data.result_info?.total_pages>1 ||
     (data.result_info?.total_count??0)>data.result.length ||
     data.result.some(s=>!["free","partners_free"].includes(s?.rate_plan?.id) || Number(s.price)!==0))
    throw new Failure(409,"A verified free-only image account is required")
}
async function imageResponse(res) {
  if(!res.ok){
    const status=res.status
    let messages=""
    try { const error=await boundedJSON(res,65536);messages=JSON.stringify(error).toLowerCase() } catch {}
    if(/quota|daily (limit|allocation)|daily free/.test(messages) && [403,429].includes(status))
      throw Object.assign(new Failure(429,quotaMessage),{safeFallback:true,dailyExhausted:true})
    if([401,403,429].includes(status))
      throw Object.assign(new Failure(status===429?429:502,"Image service temporarily unavailable"),{safeFallback:true})
    throw new Failure(502,"Image generation service unavailable")
  }
  return boundedJSON(res,8*1024*1024+65536)
}
function decode(data) {
  if(typeof data!=="string" || data.length>8*1024*1024)throw new Failure(502,"Invalid image response")
  try{return Uint8Array.from(atob(data),char=>char.charCodeAt(0))}catch{throw new Failure(502,"Invalid image encoding")}
}
export async function renderImage(provider,config,input,env) {
  if(provider==="cloudflare"){
    try {await checkFreeAccount(config.account,config.key)} catch(error) {
      throw Object.assign(new Failure(409,"Free image service is currently unavailable"),{safeFallback:true,cause:error})
    }
    const response=await fetch("https://api.cloudflare.com/client/v4/accounts/"+config.account+"/ai/run/"+freeModel,{
      method:"POST",redirect:"error",headers:{Authorization:"Bearer "+config.key,"Content-Type":"application/json"},
      body:JSON.stringify({prompt:input.prompt,steps:input.steps}),signal:AbortSignal.timeout(80000)})
    const result=await imageResponse(response)
    if(result.success!==true)throw new Failure(502,"Image generation failed")
    return decode(result.result?.image)
  }
  if(provider==="gemini-image" && paidModels.includes(config.model)){
    const res=await fetch("https://generativelanguage.googleapis.com/v1beta/models/"+config.model+":generateContent",{
      method:"POST",redirect:"error",headers:{"x-goog-api-key":config.key,"Content-Type":"application/json"},
      body:JSON.stringify({contents:[{role:"user",parts:[{text:input.prompt}]}],generationConfig:{responseModalities:["TEXT","IMAGE"]}}),
      signal:AbortSignal.timeout(80000)})
    const result=await imageResponse(res)
    const parts=result.candidates?.[0]?.content?.parts
    const part=Array.isArray(parts)?parts.find(p=>!p.thought && p.inlineData?.mimeType?.startsWith("image/")):null
    return decode(part?.inlineData?.data)
  }
  if(provider==="comfyui") return comfyImage(config,input,env)
  throw new Failure(409,"Image generation is currently unavailable")
}
export function imageType(bytes){
  if(bytes[0]===255 && bytes[1]===216 && bytes[2]===255)return {ext:"jpg",mime:"image/jpeg"}
  if([137,80,78,71,13,10,26,10].every((b,i)=>bytes[i]===b))return {ext:"png",mime:"image/png"}
  throw new Failure(502,"Unsupported generated image format")
}
