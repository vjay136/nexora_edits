export class Failure extends Error {
  constructor(status, message) { super(message); this.status = status }
}
export function validatePlan(plan) {
  if (!Array.isArray(plan?.operations) || plan.operations.length < 1 || plan.operations.length > 8) {
    throw new Failure(422, "The provider could not propose a supported edit")
  }
  const ranges = { brightness: [-0.5, 0.5], contrast: [0.5, 2], saturation: [0, 2] }
  return { operations: plan.operations.map(op => {
    if (Object.hasOwn(ranges, op?.type)) {
      const [min,max] = ranges[op.type]
      if (Number.isFinite(op.value) && op.value >= min && op.value <= max) return {type: op.type, value: op.value}
    }
    if (op?.type === "rotate" && [-90,90,180].includes(op.value)) return {type: op.type, value:op.value}
    if (op?.type === "caption" && typeof op.text === "string" && op.text.length <= 80 && !/[\u0000-\u001f\u007f-\u009f]/u.test(op.text)) return {type:"caption", text:op.text}
    throw new Failure(422, "The provider proposed an unsupported edit")
  }) }
}
const encode = bytes => btoa(String.fromCharCode(...bytes))
const decode = value => Uint8Array.from(atob(value), c => c.charCodeAt(0))
async function master(value) {
  const bytes = decode(value)
  if (bytes.length !== 32) throw new Error("Invalid encryption configuration")
  return crypto.subtle.importKey("raw", bytes, "AES-GCM", false, ["encrypt","decrypt"])
}
export async function seal(secret, owner, masterKey) {
  const iv = crypto.getRandomValues(new Uint8Array(12))
  const data = await crypto.subtle.encrypt({name:"AES-GCM",iv,additionalData:new TextEncoder().encode(owner)},
    await master(masterKey), new TextEncoder().encode(secret))
  return encode(iv) + "." + encode(new Uint8Array(data))
}
export async function unseal(encoded, owner, masterKey) {
  const [iv,data] = encoded.split(".")
  return new TextDecoder().decode(await crypto.subtle.decrypt({name:"AES-GCM",iv:decode(iv),
    additionalData:new TextEncoder().encode(owner)}, await master(masterKey),decode(data)))
}
export async function boundedJSON(message, limit) {
  const reader = message.body?.getReader()
  if (!reader) throw new Failure(400,"Missing request body")
  const chunks = []
  let length = 0
  try {
    while (true) {
      const {done,value} = await reader.read()
      if (done) break
      length += value.byteLength
      if (length > limit) { await reader.cancel(); throw new Failure(413,"Message too large") }
      chunks.push(value)
    }
  } finally { reader.releaseLock() }
  const bytes = new Uint8Array(length)
  let offset = 0
  for (const chunk of chunks) { bytes.set(chunk,offset); offset += chunk.length }
  try { return JSON.parse(new TextDecoder().decode(bytes)) } catch { throw new Failure(400,"Invalid JSON") }
}
