import {Failure, boundedJSON} from "./logic.mjs"
const model = "@cf/black-forest-labs/flux-1-schnell"
const maxResponse = 8 * 1024 * 1024
export async function imageAction({input,uid,auth,env,reserve,publishable,config}) {
  const {action} = input
  const account=config?.account
  if (action === "image-status") return {available:Boolean(account && config?.key)}
  if (action !== "image-generate" || typeof input.prompt!=="string" || !input.prompt.trim() || input.prompt.length>2000 ||
      !Number.isInteger(input.steps) || input.steps<1 || input.steps>8) throw new Failure(400,"Invalid image generation request")
  const key=config?.key
  if (!account || !key) throw new Failure(409,"Image generation is currently unavailable")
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
    method:"POST",headers:{Authorization:auth,apikey:publishable || env("SUPABASE_ANON_KEY"),"Content-Type":"image/jpeg"},
    body:bytes,signal:AbortSignal.timeout(20000)})
  if (!result.ok) throw new Failure(503,"Unable to store the generated image")
  return {path}
}
