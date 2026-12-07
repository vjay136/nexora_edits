import {Failure,boundedJSON,seal,unseal} from "./logic.mjs"
import {checkComfy,comfyConfig} from "./comfy.mjs"
import {checkFreeAccount,paidModels} from "./image-providers.mjs"
const gemini="https://generativelanguage.googleapis.com/v1beta/models/"
const model="@cf/black-forest-labs/flux-1-schnell"
export async function sharedConfig(id,rpc,env) {
  const [row] = await rpc("global_get",{provider_id:id})
  if (!row) return null
  return {...row.config,key:await unseal(row.ciphertext,"studio/"+id,env("AI_KEY_ENCRYPTION_KEY"))}
}
export async function adminAction({input,user,rpc,env}) {
  if (!user.email_confirmed_at || user.app_metadata?.nexora_role!=="admin") throw new Failure(403,"Administrator access required")
  const uid=user.id
  if (input.action==="admin-list") return {providers:await rpc("global_list",{uid})}
  if (input.action==="admin-image-status") {
    const usage=await rpc("route_usage",{uid})
    return {route:await rpc("route_status",{}),usage}
  }
  if (input.action==="admin-image-route") {
    if(!["cloudflare","comfyui","gemini-image","off"].includes(input.provider) ||
        !Number.isInteger(input.limit) || input.limit<1 || input.limit>10000 ||
        (input.provider==="gemini-image" && input.confirmPaid!==true)) throw new Failure(400,"Confirm the selected route and daily limit")
    await rpc("route_set",{uid,selected:input.provider,cap:input.limit,allow_paid:input.confirmPaid===true,enable_fallback:input.freeFallback===true})
    return {saved:true}
  }
  const id=input.provider
  if (!["gemini","cloudflare","replicate","gemini-image","comfyui"].includes(id)) throw new Failure(400,"Unknown provider")
  if(input.action==="admin-remove"){
    await rpc("global_set",{uid,provider_id:id,sealed:null,settings:{}})
    return {removed:true}
  }
  if(input.action!=="admin-save" || typeof input.key!=="string" || !/^[A-Za-z0-9._-]{20,200}$/.test(input.key))
    throw new Failure(400,"Invalid credential")
  const config={}
  let url,headers
  await rpc("global_list",{uid})
  if(id==="comfyui"){
    const settings=comfyConfig(input)
    await checkComfy(settings,env,input.key)
    await rpc("global_set",{uid,provider_id:id,sealed:await seal(input.key,"studio/"+id,env("AI_KEY_ENCRYPTION_KEY")),settings})
    return {saved:true}
  }
  if(id==="gemini" || id==="gemini-image"){
    if(!/^gemini-[a-z0-9.-]{1,72}$/.test(input.model))throw new Failure(400,"Invalid Gemini model")
    if(id==="gemini-image"){
      if(!paidModels.includes(input.model) || !Number.isFinite(input.estimateUsd) || input.estimateUsd<=0 || input.estimateUsd>100)
        throw new Failure(400,"Choose a supported image model and enter its estimated USD cost per request")
      config.estimateUsd=input.estimateUsd
    }
    config.model=input.model; url=gemini+input.model; headers={"x-goog-api-key":input.key}
  }else if(id==="cloudflare"){
    if(!/^[a-f0-9]{32}$/.test(input.account))throw new Failure(400,"Invalid Cloudflare account ID")
    await checkFreeAccount(input.account,input.key)
    config.account=input.account;url="https://api.cloudflare.com/client/v4/accounts/"+input.account+"/ai/models/search?name="+encodeURIComponent(model)
    headers={Authorization:"Bearer "+input.key}
  }else{
    config.enabled=input.enablePaidVideo===true
    url="https://api.replicate.com/v1/account";headers={Authorization:"Bearer "+input.key}
  }
  const response=await fetch(url,{headers,redirect:"error",signal:AbortSignal.timeout(15000)})
  if(!response.ok){await response.body?.cancel();throw new Failure(422,"Provider credential verification failed")}
  const metadata=await boundedJSON(response,1048576)
  if(["gemini","gemini-image"].includes(id) && !metadata.supportedGenerationMethods?.includes("generateContent")) throw new Failure(422,"Model does not support generation")
  if(id==="cloudflare" && (!metadata.success || !metadata.result?.some(item=>item.name===model))) throw new Failure(422,"Image model unavailable")
  if(id==="replicate" && !metadata.username)throw new Failure(422,"Unable to verify Replicate account")
  await rpc("global_set",{uid,provider_id:id,sealed:await seal(input.key,"studio/"+id,env("AI_KEY_ENCRYPTION_KEY")),settings:config})
  return {saved:true}
}
