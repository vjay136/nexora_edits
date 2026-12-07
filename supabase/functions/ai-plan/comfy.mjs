import {Failure,boundedJSON} from "./logic.mjs"

export function comfyOrigin(env) {
  let url
  try {url=new URL(env("COMFYUI_ORIGIN"))} catch {throw new Failure(409,"Self-hosted image service is not configured")}
  if(url.protocol!=="https:" || url.username || url.password || url.search || url.hash || url.pathname!=="/" ||
     !/^(?:[a-z0-9-]+\.)+[a-z]{2,}$/i.test(url.hostname) || /\.(?:local|internal|localhost)$/i.test(url.hostname))
    throw new Failure(409,"Self-hosted image origin must be a deployment-configured HTTPS hostname")
  return url.origin
}

export function comfyConfig(input) {
  const family=input.family
  if (!["sd","flux"].includes(family)) throw new Failure(400,"Select a supported workflow")
  const settings={family}
  for(const field of family==="sd"?["checkpoint"]:["checkpoint","clipL","t5","vae"]){
    if(typeof input[field]!=="string" || !/^[A-Za-z0-9_][A-Za-z0-9_. -]{0,120}\.safetensors$/i.test(input[field]))
      throw new Failure(400,"Use a model filename ending in .safetensors")
    settings[field]=input[field]
  }
  return settings
}
export function buildWorkflow(config,prompt,steps,seed) {
  const flux=config.family==="flux"
  const graph={
    "1":flux?{class_type:"UNETLoader",inputs:{unet_name:config.checkpoint,weight_dtype:"default"}}:
      {class_type:"CheckpointLoaderSimple",inputs:{ckpt_name:config.checkpoint}},
    "2":{class_type:"CLIPTextEncode",inputs:{clip:flux?["9",0]:["1",1],text:prompt}},
    "3":{class_type:"ConditioningZeroOut",inputs:{conditioning:["2",0]}},
    "4":{class_type:flux?"EmptySD3LatentImage":"EmptyLatentImage",inputs:{width:flux?1024:512,height:flux?1024:512,batch_size:1}},
    "5":{class_type:"KSampler",inputs:{model:["1",0],positive:["2",0],negative:["3",0],latent_image:["4",0],
      seed,steps:flux?steps:steps*4,cfg:flux?1:7,sampler_name:"euler",scheduler:flux?"simple":"normal",denoise:1}},
    "6":{class_type:"VAEDecode",inputs:{samples:["5",0],vae:flux?["10",0]:["1",2]}},
    "7":{class_type:"SaveImage",inputs:{images:["6",0],filename_prefix:"nexora"}}
  }
  if(flux) {
    graph["9"]={class_type:"DualCLIPLoader",inputs:{clip_name1:config.clipL,clip_name2:config.t5,type:"flux"}}
    graph["10"]={class_type:"VAELoader",inputs:{vae_name:config.vae}}
  }
  return graph
}
async function call(origin,route,key,options={}) {
  const res=await fetch(origin+route,{...options,headers:{Authorization:"Bearer "+key,"Content-Type":"application/json"},
    redirect:"error",signal:AbortSignal.timeout(8000)})
  if(!res.ok){await res.body?.cancel();throw new Failure(502,"Self-hosted image service unavailable")}
  return res
}
export async function checkComfy(config,env,key){
  const origin=comfyOrigin(env)
  const probe=await fetch(origin+"/system_stats",{redirect:"error",signal:AbortSignal.timeout(8000)})
  await probe.body?.cancel()
  if(![401,403].includes(probe.status))throw new Failure(422,"Protect ComfyUI behind a bearer-authenticated reverse proxy first")
  const graph=buildWorkflow(config,"test",4,1)
  const types=[...new Set(Object.values(graph).map(node=>node.class_type))]
  await Promise.all(types.map(async name=>{
    const meta=await boundedJSON(await call(origin,"/object_info/"+name,key),1024*1024)
    const fields=meta?.[name]?.input?.required
    if(!fields)throw new Failure(422,"Workflow node unavailable: "+name)
    const node=Object.values(graph).find(n=>n.class_type===name)
    for(const [field,value] of Object.entries(node.inputs)) {
      if(typeof value==="string" && value.endsWith(".safetensors") && !fields[field]?.[0]?.includes(value))
        throw new Failure(422,"Configured model is missing on the image host")
    }
  }))
}
export async function comfyImage(config,input,env) {
  const origin=comfyOrigin(env)
  const graph=buildWorkflow(config,input.prompt,input.steps,crypto.getRandomValues(new Uint32Array(1))[0])
  const job=await boundedJSON(await call(origin,"/prompt",config.key,{method:"POST",body:JSON.stringify({prompt:graph,client_id:crypto.randomUUID()})}),32768)
  if(!/^[a-f0-9-]{36}$/i.test(job.prompt_id))throw new Failure(502,"Image host rejected workflow")
  const deadline=Date.now()+65000
  do{
    const history=await boundedJSON(await call(origin,"/history/"+job.prompt_id,config.key),1024*1024)
    const record=history[job.prompt_id]
    if(record?.status?.status_str==="error")throw new Failure(502,"Self-hosted rendering failed")
    const image=record?.outputs?.["7"]?.images?.[0]
    if(image) {
      if(image.type!=="output" || image.subfolder || !/^nexora[a-zA-Z0-9_.-]*\.png$/.test(image.filename))
        throw new Failure(502,"Unexpected image result")
      const res=await call(origin,"/view?"+new URLSearchParams({filename:image.filename,type:"output"}),config.key)
      const reader=res.body?.getReader()
      if(!reader)throw new Failure(502,"Missing image bytes")
      const chunks=[];let length=0
      try{while(true){const part=await reader.read();if(part.done)break
        length+=part.value.length
        if(length>6*1024*1024){await reader.cancel();throw new Failure(413,"Image exceeded size limit")}
        chunks.push(part.value)
      }}finally{reader.releaseLock()}
      const bytes=new Uint8Array(length);let offset=0
      for(const chunk of chunks){bytes.set(chunk,offset);offset+=chunk.length}
      return bytes
    }
    await new Promise(resolve=>setTimeout(resolve,1200))
  }while(Date.now()<deadline)
  // Remove a queued job by its own ID. Never interrupt the host's active worker.
  await call(origin,"/queue",config.key,{method:"POST",body:JSON.stringify({delete:[job.prompt_id]})}).catch(()=>{})
  throw new Failure(504,"Self-hosted rendering timed out")
}
