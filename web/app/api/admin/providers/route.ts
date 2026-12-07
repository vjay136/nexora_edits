const base=process.env.NEXT_PUBLIC_SUPABASE_URL || "https://fjxoaibaoenbigncqtxr.supabase.co"
const publishable=process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY || "sb_publishable_j6dK2iYj16yTsknycBArxg_2wxSUytV"
export async function POST(request:Request) {
  const headers={"Cache-Control":"no-store"}
  const origin=request.headers.get("origin")
  const upstream=new URL(request.url)
  const expectedOrigin=upstream.protocol+"//"+(request.headers.get("host") || upstream.host)
  if(origin && origin!==expectedOrigin) return Response.json({error:"Invalid origin"},{status:403,headers})
  const auth=request.headers.get("authorization") || ""
  if(!auth.startsWith("Bearer "))return Response.json({error:"Sign in required"},{status:401,headers})
  if(!request.headers.get("content-type")?.startsWith("application/json") || Number(request.headers.get("content-length"))>8192)
    return Response.json({error:"Invalid request"},{status:400,headers})
  try {
    const reader=request.body?.getReader()
    if(!reader)throw Error()
    let length=0
    const decoder=new TextDecoder()
    let raw=""
    try {
      while(true){
        const {done,value}=await reader.read()
        if(done)break
        length+=value.length
        if(length>8192){await reader.cancel();throw Error()}
        raw+=decoder.decode(value,{stream:true})
      }
    } finally {reader.releaseLock()}
    const data=JSON.parse(raw+decoder.decode())
    if(!["admin-list","admin-remove","admin-save","admin-image-route","admin-image-status"].includes(data?.action))throw Error()
    const response=await fetch(base+"/functions/v1/ai-plan",{method:"POST",cache:"no-store",redirect:"error",
      headers:{apikey:publishable,Authorization:auth,"Content-Type":"application/json"},
      body:JSON.stringify(data),signal:AbortSignal.timeout(25000)})
    const result=await response.json()
    return Response.json(result,{status:response.status,headers})
  }catch{return Response.json({error:"Unable to process provider request"},{status:400,headers})}
}
