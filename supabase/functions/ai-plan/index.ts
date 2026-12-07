import { Failure, boundedJSON, validatePlan, validateStoryboard } from "./logic.mjs"
import { clipPlan } from "./clip-plan.mjs"
import { transcribe } from "./transcribe.mjs"
import { assist } from "./assist.mjs"
import { imageAction } from "./image.mjs"
import { adminAction, sharedConfig } from "./admin.mjs"
import { videoAction } from "./video.mjs"

const env = (name: string) => Deno.env.get(name) || ""
const base = env("SUPABASE_URL")
const service = JSON.parse(env("SUPABASE_SECRET_KEYS") || "{}").default || env("SUPABASE_SERVICE_ROLE_KEY")
const publishable = JSON.parse(env("SUPABASE_PUBLISHABLE_KEYS") || "{}").default || env("SUPABASE_ANON_KEY")
const gemini = "https://generativelanguage.googleapis.com/v1beta/models/"
const reply = (body: unknown, status = 200) => Response.json(body, {status,headers:{"cache-control":"no-store"}})

async function rpc(name: string, args: object) {
  const res = await fetch(base + "/rest/v1/rpc/nexora_ai_" + name, {method:"POST",
    headers:{apikey:service,...(service.startsWith("sb_secret_") ? {} : {Authorization:"Bearer " + service}),"Content-Type":"application/json"},
    body:JSON.stringify(args),signal:AbortSignal.timeout(10000)})
  if (!res.ok) {
    if(name==="image_begin" && res.status===428) throw Object.assign(new Failure(429,"Image generation quota exhausted. Try again after the next UTC reset."),{safeFallback:true})
    if(res.status===429)throw new Failure(429,name==="image_begin"?"Image generation quota exhausted. Try again after the next UTC reset.":"Daily video limit reached")
    throw new Failure(503,"AI database unavailable")
  }
  return res.status === 204 ? null : res.text().then(t => t ? JSON.parse(t) : null)
}
async function reserve(uid: string, category: string) {
  if (!(await rpc("reserve",{uid,category}))) throw new Failure(429,"Daily AI limit reached")
}
async function provider(path: string, key: string, body?: object) {
  const res = await fetch(gemini + path, {method:body ? "POST":"GET",redirect:"error",
    headers:{"x-goog-api-key":key,"Content-Type":"application/json"},
    body:body ? JSON.stringify(body):undefined, signal:AbortSignal.timeout(30000)})
  if (!res.ok) {
    await res.body?.cancel()
    if (res.status === 429) throw new Failure(429,"The edit service reached its quota")
    throw new Failure(502,"The edit service could not complete the request")
  }
  return boundedJSON(res,1048576)
}
Deno.serve(async req => {
  try {
    if (req.method !== "POST") return reply({error:"POST required"},405)
    const auth = req.headers.get("Authorization") || ""
    if (!/^Bearer [^ ]+$/i.test(auth)) throw new Failure(401,"Sign in required")
    const verified = await fetch(base + "/auth/v1/user", {headers:{apikey:service,Authorization:auth},signal:AbortSignal.timeout(10000)})
    if (!verified.ok) throw new Failure(401,"Session expired")
    const user = await verified.json()
    if (!user.email_confirmed_at || !user.id) throw new Failure(403,"Verify your email")
    const uid = user.id
    if (new URL(req.url).pathname.endsWith("/transcribe")) {
      return reply(await transcribe(await boundedJSON(req, 641000), () => sharedConfig("gemini",rpc,env),
        () => reserve(uid,"plan"),provider))
    }
    if (new URL(req.url).pathname.endsWith("/video-plan")) {
      return reply(await clipPlan(await boundedJSON(req, 8192), () => sharedConfig("gemini",rpc,env), () => reserve(uid,"plan"),provider))
    }
    if (new URL(req.url).pathname.endsWith("/assist")) {
      const input = await boundedJSON(req, 360000)
      return reply(await assist(input, () => sharedConfig("gemini",rpc,env),
        () => reserve(uid,"plan"), provider))
    }
    const input = await boundedJSON(req,8192)
    const action = input?.action ?? "plan"
    if (typeof action==="string" && action.startsWith("admin-")) return reply(await adminAction({input,user,rpc,env}))
    if (["attach","detach","image-attach","image-detach"].includes(action)) throw new Failure(403,"Administrator access required")
    if (["video-list","video-create","video-status","video-cancel"].includes(action)) {
      const config=await sharedConfig("replicate",rpc,env)
      return reply(await videoAction({input,uid,auth,env,rpc,service,publishable,config}))
    }
    if (["image-status","image-generate"].includes(action)) {
      return reply(await imageAction({input,uid,auth,env,rpc,publishable}))
    }
    const storyboard = action === "storyboard"
    if ((!storyboard && action !== "plan") || typeof input.prompt !== "string" || !input.prompt.trim() || input.prompt.length>2000)
      throw new Failure(400,"Enter an edit request under 2001 characters")
    const config=await sharedConfig("gemini",rpc,env)
    if (!config) throw new Failure(409,"AI photo editing is currently unavailable")
    await reserve(uid,"plan")
    const result = await provider(config.model + ":generateContent",config.key,{
      systemInstruction:{parts:[{text:storyboard
        ? "Produce a storyboard as JSON with title (up to 80 characters) and 1-8 shots. Each shot contains scene (visible action, limit 240), camera (framing/movement, limit 160), seconds (integer 1 to 60), overlay (screen text, limit 100), voiceover (limit 240), music (mood/cue, limit 160). All fields required. Use empty strings for optional overlay, voiceover or music. No control characters. Base the sequence on the user's script."
        : "Translate the requested photo edit into JSON {operations:[...]}. Allowed operations: brightness value -0.5 to 0.5, contrast value 0.5 to 2, saturation value 0 to 2, rotate value -90/90/180, caption text up to 80 characters. Each operation has type and value or text. At most 8. For unsupported requests return an empty array of operations."}]},
      contents:[{role:"user",parts:[{text:input.prompt}]}],
      generationConfig:{responseMimeType:"application/json",maxOutputTokens:storyboard ? 4096 : 1024}
    })
    let plan
    try { plan=JSON.parse(result.candidates[0].content.parts.filter((p:{thought?:boolean})=>!p.thought).map((p:{text:string})=>p.text).join("")) }
    catch { throw new Failure(422,"The assistant could not propose an edit") }
    return reply(storyboard ? validateStoryboard(plan) : validatePlan(plan))
  } catch (e) {
    if (e instanceof Failure) return reply({error:e.message},e.status)
    return reply({error:"The AI service is unavailable"},503)
  }
})
