import {Failure,boundedJSON,seal,unseal} from "./logic.mjs"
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
  const id=input.provider
  if (!["gemini","cloudflare","replicate"].includes(id)) throw new Failure(400,"Unknown provider")
  if(input.action==="admin-remove"){
    await rpc("global_set",{uid,provider_id:id,sealed:null,settings:{}})
    return {removed:true}
  }
  if(input.action!=="admin-save" || typeof input.key!=="string" || !/^[A-Za-z0-9._-]{20,200}$/.test(input.key))
    throw new Failure(400,"Invalid credential")
  const config={}
  let url,headers
  if(id==="gemini"){
    if(!/^gemini-[a-z0-9.-]{1,72}$/.test(input.model))throw new Failure(400,"Invalid Gemini model")
    config.model=input.model; url=gemini+input.model; headers={"x-goog-api-key":input.key}
  }else if(id==="cloudflare"){
    if(!/^[a-f0-9]{32}$/.test(input.account))throw new Failure(400,"Invalid Cloudflare account ID")
    config.account=input.account;url="https://api.cloudflare.com/client/v4/accounts/"+input.account+"/ai/models/search?name="+encodeURIComponent(model)
    headers={Authorization:"Bearer "+input.key}
  }else{
    config.enabled=input.enablePaidVideo===true
    url="https://api.replicate.com/v1/account";headers={Authorization:"Bearer "+input.key}
  }
  await rpc("global_list",{uid}) // Recheck operator privileges before validating any submitted credential.
  const response=await fetch(url,{headers,redirect:"error",signal:AbortSignal.timeout(15000)})
  if(!response.ok){await response.body?.cancel();throw new Failure(422,"Provider credential verification failed")}
  const metadata=await boundedJSON(response,1048576)
  if(id==="gemini" && !metadata.supportedGenerationMethods?.includes("generateContent")) throw new Failure(422,"Model cannot generate edit plans")
  if(id==="cloudflare" && (!metadata.success || !metadata.result?.some(item=>item.name===model))) throw new Failure(422,"Image model unavailable")
  if(id==="replicate" && !metadata.username)throw new Failure(422,"Unable to verify Replicate account")
  await rpc("global_set",{uid,provider_id:id,sealed:await seal(input.key,"studio/"+id,env("AI_KEY_ENCRYPTION_KEY")),settings:config})
  return {saved:true}
}
