import {Failure} from "./logic.mjs"
import {freeModel,imageType,renderImage,quotaMessage} from "./image-providers.mjs"
import {sharedConfig} from "./admin.mjs"

export async function imageAction({input,uid,auth,env,rpc,publishable}) {
  const status=await rpc("route_status",{})
  const route=status.provider
  const budgetReached=status.attempts>=status.dailyLimit
  const quotaReached=status.quotaExhausted || (route==="cloudflare" && status.neurons+Math.ceil(19.2+9.6*(input.steps??1))>10000)
  const primary=route==="off"?null:await sharedConfig(route,rpc,env)
  const standby=route==="cloudflare" && status.fallbackEnabled ? await sharedConfig("comfyui",rpc,env):null
  const useStandby=!primary || quotaReached || status.temporarilyUnavailable
  if(input.action==="image-status")return {
    available:Boolean(!budgetReached && (useStandby?standby:primary)),
    quotaExhausted:Boolean(budgetReached || (quotaReached && !standby)),
    costClass:route==="gemini-image"?"paid":route==="comfyui" || (useStandby && standby)?"self-hosted":"free"
  }
  if(input.action!=="image-generate" || typeof input.prompt!=="string" || !input.prompt.trim() || input.prompt.length>2000 ||
     !Number.isInteger(input.steps) || input.steps<1 || input.steps>8)throw new Failure(400,"Invalid image generation request")
  if(budgetReached || (quotaReached && !standby))throw new Failure(429,quotaMessage)
  if(useStandby && !standby)throw new Failure(409,"Image generation is currently unavailable")
  if(route==="gemini-image" && input.confirmPaid!==true)throw new Failure(409,"Paid image generation requires confirmation. Refresh availability first.")
  if(useStandby)return attempt("comfyui",standby,null)
  try {return await attempt(route,primary,null)} catch(error) {
    if(!standby || error.safeFallback!==true)throw error
    return attempt("comfyui",standby,error.priorRun??null)
  }

  async function attempt(route,config,priorRun) {
    const modelId=route==="cloudflare"?freeModel:route==="comfyui"?config.checkpoint:config.model
    const run=await rpc("image_begin",{owner:uid,selected:route,model_id:modelId,steps:input.steps,prior_run:priorRun})
    try{
      const bytes=await renderImage(route,config,input,env)
      const {ext,mime}=imageType(bytes)
      const path=uid+"/"+run+"."+ext
      const result=await fetch(env("SUPABASE_URL")+"/storage/v1/object/generated-media/"+path,{
        method:"POST",headers:{Authorization:auth,apikey:publishable,"Content-Type":mime},
        body:bytes,signal:AbortSignal.timeout(20000)})
      if(!result.ok)throw new Failure(503,"Unable to store generated image")
      await rpc("image_finish",{owner:uid,run_id:run,outcome:"succeeded",path})
      return {path}
    }catch(error){
      const outcome=error.dailyExhausted?"quota":error.safeFallback===true?"unavailable":"failed"
      await rpc("image_finish",{owner:uid,run_id:run,outcome,path:null})
      if(error.safeFallback===true)error.priorRun=run
      throw error
    }
  }
}
