import {Failure,boundedJSON} from "./logic.mjs"
const uuid=/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/
const states=new Set(["starting","processing","succeeded","failed","canceled","aborted"])
const origin="https://api.replicate.com/v1/"
export function outputURL(value) {
  try {
    const url = new URL(Array.isArray(value)?value[0]:value)
    if (url.protocol==="https:" && !url.username && !url.password && !url.port &&
        (url.hostname==="replicate.delivery" || url.hostname.endsWith(".replicate.delivery"))) return url.href
  } catch {}
  return null
}
export async function videoAction({input,uid,auth,env,rpc,service,publishable,config}) {
  const key=config?.key
  const enabled=config?.enabled===true && Boolean(key)
  const table=env("SUPABASE_URL")+"/rest/v1/nexora_video_jobs?owner_id=eq."+uid
  const headers={apikey:service,"Content-Type":"application/json",
    ...(service.startsWith("sb_secret_")?{}:{Authorization:"Bearer "+service})}
  async function db(url,body) {
    const res=await fetch(url,{method:body?"PATCH":"GET",headers,body:body?JSON.stringify(body):undefined,
      signal:AbortSignal.timeout(10000)})
    if (!res.ok) throw new Failure(503,"Video job store unavailable")
    return body?null:await boundedJSON(res,100000)
  }
  async function provider(path,body) {
    const res=await fetch(origin+path,{method:body?"POST":"GET",redirect:"error",headers:{
      Authorization:"Bearer "+key,"Content-Type":"application/json","Cancel-After":"5m"},
      body:body?JSON.stringify(body):undefined,signal:AbortSignal.timeout(15000)})
    if (!res.ok) {
      await res.body?.cancel()
      throw new Failure(res.status===429?429:502,"Video generation service rejected the request")
    }
    return boundedJSON(res,1048576)
  }
  const fields="id,status,model,prompt,created_at"
  if(input.action==="video-list") return {enabled,jobs:await db(table+"&select="+fields+"&order=created_at.desc&limit=10")}
  if(!uuid.test(input.job)) throw new Failure(400,"Invalid job ID")
  const row=table+"&id=eq."+input.job
  const get=async()=>{const [job]=await db(row+"&select="+fields+",provider_id");if(!job)throw new Failure(404,"Job not found");return job}
  const start=input.action==="video-create"
  if (!start && !["video-status","video-cancel"].includes(input.action))throw new Failure(400,"Unknown video request")
  if(start) {
    if(!enabled)throw new Failure(409,"Video generation is currently unavailable")
    if(input.confirmCost!==true || typeof input.prompt!=="string" || !input.prompt.trim() || input.prompt.length>1500)
      throw new Failure(400,"Confirm the video generation request")
    const image=input.image
    if(image && (typeof image!=="string" || !image.startsWith(uid+"/") || !uuid.test(image.slice(uid.length+1,-4)) || !image.endsWith(".jpg")))
      throw new Failure(400,"Invalid input image")
    const model="wan-video/wan-2.2-"+(image?"i2v":"t2v")+"-fast"
    const metadata=await provider("models/"+model)
    const version=metadata.latest_version
    const properties=version?.openapi_schema?.components?.schemas?.Input?.properties
    if(!/^[0-9a-f]{64}$/.test(version?.id) || !properties?.prompt) throw new Failure(502,"Video model schema unavailable")
    const params={prompt:input.prompt}
    if(image) {
      const field=["image","start_image","first_frame_image"].find(name=>properties[name])
      if(!field)throw new Failure(502,"Model does not support the selected image")
      const res=await fetch(env("SUPABASE_URL")+"/storage/v1/object/sign/user-media/"+image,{method:"POST",
        headers:{apikey:publishable,Authorization:auth,"Content-Type":"application/json"},body:JSON.stringify({expiresIn:900}),signal:AbortSignal.timeout(10000)})
      if(!res.ok)throw new Failure(422,"Input image is unavailable")
      const signed=(await boundedJSON(res,8192)).signedURL
      if(typeof signed!=="string" || !signed.startsWith("/object/sign/user-media/"+image+"?"))throw new Failure(502,"Invalid private media link")
      params[field]=env("SUPABASE_URL")+"/storage/v1"+signed
    }
    if(await rpc("video_claim",{uid,job:input.job,model_id:model,instruction:input.prompt})){
      try {
        const job=await provider("predictions",{version:version.id,input:params})
        if(!/^[a-z0-9]{8,80}$/.test(job.id))throw new Failure(502,"Invalid provider job")
        await db(row,{provider_id:job.id,status:states.has(job.status)?job.status:"starting"})
      } catch(e) {
        await db(row,{status:"submission_unknown"})
        throw e
      }
    }
  }
  const job=await get()
  const basic={id:job.id,status:job.status,prompt:job.prompt}
  if(!job.provider_id || start || ["failed","canceled","aborted"].includes(job.status))return basic
  if(!key)throw new Failure(409,"Video service is currently unavailable")
  const current=await provider("predictions/"+job.provider_id)
  let result=current
  if(input.action==="video-cancel" && ["starting","processing"].includes(current.status))
    result=await provider("predictions/"+job.provider_id+"/cancel",{})
  if(!states.has(result.status))throw new Failure(502,"Invalid provider status")
  if(job.status!==result.status)await db(row,{status:result.status})
  return {...basic,status:result.status,output:result.status==="succeeded"?outputURL(result.output):null}
}
