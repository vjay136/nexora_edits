import {Failure, boundedJSON, seal, unseal} from "./logic.mjs"
const model = "@cf/black-forest-labs/flux-1-schnell"
const maxResponse = 8 * 1024 * 1024
export async function imageAction({input,uid,auth,env,rpc,reserve}) {
  const {action} = input
  if (action === "image-detach") { await rpc("image_remove",{uid}); return {removed:true} }
  if (action === "image-attach") {
    const {account,key} = input
    if (!/^[a-f0-9]{32}$/.test(account) || typeof key !== "string" || !/^[A-Za-z0-9._-]{20,180}$/.test(key))
      throw new Failure(400,"Invalid Cloudflare account ID or token")
    await reserve(uid,"attach")
    const check = await fetch("https://api.cloudflare.com/client/v4/accounts/" + account + "/ai/models/search?name=" + encodeURIComponent(model),
      {headers:{Authorization:"Bearer " + key},redirect:"error",signal:AbortSignal.timeout(10000)})
    if (!check.ok) { await check.body?.cancel(); throw new Failure(422,"Check Cloudflare account ID and Workers AI permissions") }
    const data = await boundedJSON(check,1048576)
    if (data.success !== true || !data.result?.some(m=>m.name===model)) throw new Failure(422,"FLUX.1 Schnell is unavailable for this account")
    await rpc("image_set",{uid,account,sealed:await seal(key,"image/"+uid,env("AI_KEY_ENCRYPTION_KEY"))})
    return {attached:true}
  }
  const [own] = await rpc("image_get",{uid})
  const account = own?.account_id || env("CLOUDFLARE_ACCOUNT_ID")
  if (action === "image-status") return {attached:Boolean(own),available:Boolean(account && (own || env("CLOUDFLARE_AI_TOKEN"))),model}
  if (action !== "image-generate" || typeof input.prompt!=="string" || !input.prompt.trim() || input.prompt.length>2000 ||
      !Number.isInteger(input.steps) || input.steps<1 || input.steps>8) throw new Failure(400,"Invalid image generation request")
  const key = own ? await unseal(own.ciphertext,"image/"+uid,env("AI_KEY_ENCRYPTION_KEY")) : env("CLOUDFLARE_AI_TOKEN")
  if (!account || !key) throw new Failure(409,"Attach a Workers AI token first")
  await reserve(uid,"image")
  const generated = await fetch("https://api.cloudflare.com/client/v4/accounts/"+account+"/ai/run/"+model,
    {method:"POST",redirect:"error",headers:{Authorization:"Bearer "+key,"Content-Type":"application/json"},
    body:JSON.stringify({prompt:input.prompt,steps:input.steps}),signal:AbortSignal.timeout(90000)})
  if (!generated.ok) {
    await generated.body?.cancel()
    throw new Failure(generated.status===429?429:502,generated.status===429?"Workers AI quota reached":"Image provider rejected the request")
  }
  const data = await boundedJSON(generated,maxResponse)
  if (data.success!==true || typeof data.result?.image!=="string") throw new Failure(502,"Invalid image response")
  const bytes = Uint8Array.from(atob(data.result.image), c=>c.charCodeAt(0))
  if (bytes[0]!==255 || bytes[1]!==216 || bytes[2]!==255) throw new Failure(502,"The provider returned an unsupported image format")
  const path = uid + "/" + crypto.randomUUID() + ".jpg"
  const result = await fetch(env("SUPABASE_URL")+"/storage/v1/object/generated-media/"+path,{
    method:"POST",headers:{Authorization:auth,apikey:env("SUPABASE_ANON_KEY"),"Content-Type":"image/jpeg"},
    body:bytes,signal:AbortSignal.timeout(20000)})
  if (!result.ok) throw new Failure(503,"Unable to store the generated image")
  return {path}
}
