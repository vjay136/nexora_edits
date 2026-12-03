import { Failure, boundedJSON, seal, unseal, validatePlan } from "./logic.mjs"
import { imageAction } from "./image.mjs"

const env = (name: string) => Deno.env.get(name) || ""
const base = env("SUPABASE_URL")
const service = env("SUPABASE_SERVICE_ROLE_KEY")
const defaultModel = env("GEMINI_MODEL") || "gemini-3.5-flash-lite"
const gemini = "https://generativelanguage.googleapis.com/v1beta/models/"
const reply = (body: unknown, status = 200) => Response.json(body, {status,headers:{"cache-control":"no-store"}})

async function rpc(name: string, args: object) {
  const res = await fetch(base + "/rest/v1/rpc/nexora_ai_" + name, {method:"POST",
    headers:{apikey:service,Authorization:"Bearer " + service,"Content-Type":"application/json"},
    body:JSON.stringify(args),signal:AbortSignal.timeout(10000)})
  if (!res.ok) throw new Failure(503,"AI database unavailable")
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
    if (res.status === 429) throw new Failure(429,"Gemini quota reached")
    throw new Failure(502,"Gemini rejected the key, model, or request")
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
    const input = await boundedJSON(req,8192)
    const action = input?.action ?? "plan"
    if (typeof action === "string" && action.startsWith("image-")) {
      return reply(await imageAction({input,uid,auth,env,rpc,reserve}))
    }
    if (action === "detach") { await rpc("key_remove",{uid}); return reply({removed:true}) }
    if (action === "attach") {
      const {key,model} = input
      if (typeof key !== "string" || !/^[a-zA-Z0-9_-]{20,180}$/.test(key) || typeof model !== "string" ||
          !/^gemini-[a-z0-9.-]{1,72}$/.test(model)) throw new Failure(400,"Invalid provider key or model")
      await reserve(uid,"attach")
      const metadata = await provider(model,key)
      if (!metadata.supportedGenerationMethods?.includes("generateContent")) throw new Failure(422,"Model does not support content generation")
      const sealed = await seal(key,uid,env("AI_KEY_ENCRYPTION_KEY"))
      await rpc("key_set",{uid,sealed,model_name:model})
      return reply({attached:true,model})
    }
    const [own] = await rpc("key_get",{uid})
    if (action === "status") return reply({attached:Boolean(own),available:Boolean(own || env("GEMINI_API_KEY")),model:own?.model || defaultModel})
    if (action !== "plan" || typeof input.prompt !== "string" || !input.prompt.trim() || input.prompt.length>2000)
      throw new Failure(400,"Enter an edit request under 2001 characters")
    const key = own ? await unseal(own.ciphertext,uid,env("AI_KEY_ENCRYPTION_KEY")) : env("GEMINI_API_KEY")
    if (!key) throw new Failure(409,"Attach a Gemini API key in Account")
    await reserve(uid,"plan")
    const result = await provider((own?.model || defaultModel) + ":generateContent",key,{
      systemInstruction:{parts:[{text:"Translate the requested photo edit into JSON {operations:[...]}. Allowed operations: brightness value -0.5 to 0.5, contrast value 0.5 to 2, saturation value 0 to 2, rotate value -90/90/180, caption text up to 80 characters. Each operation has type and value or text. At most 8. For unsupported requests return an empty array of operations."}]},
      contents:[{role:"user",parts:[{text:input.prompt}]}],
      generationConfig:{responseMimeType:"application/json",maxOutputTokens:1024}
    })
    let plan
    try { plan=JSON.parse(result.candidates[0].content.parts.filter((p:{thought?:boolean})=>!p.thought).map((p:{text:string})=>p.text).join("")) }
    catch { throw new Failure(422,"Gemini did not return an edit plan") }
    return reply(validatePlan(plan))
  } catch (e) {
    if (e instanceof Failure) return reply({error:e.message},e.status)
    return reply({error:"The AI service is unavailable"},503)
  }
})
