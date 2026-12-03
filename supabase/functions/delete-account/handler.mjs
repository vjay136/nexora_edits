const reply = (status, data) => Response.json(data,{status,headers:{"cache-control":"no-store"}})

export async function deleteAccount(request, base, service, send) {
  try {
    if (request.method !== "POST") return reply(405,{error:"POST required"})
    const authorization = request.headers.get("authorization") || ""
    if (!/^Bearer \S+$/i.test(authorization)) return reply(401,{error:"Sign in required"})
    const sessionHeaders = {apikey:service,Authorization:authorization}
    const options = {signal:AbortSignal.timeout(10000),redirect:"error"}
    const verified = await send(base+"/auth/v1/user",{...options,headers:sessionHeaders})
    if (!verified.ok) return reply(401,{error:"Sign in again"})
    const user = await verified.json()
    if (!user.email_confirmed_at || !user.email || !/^[0-9a-f-]{36}$/i.test(user.id))
      return reply(403,{error:"Verified account required"})
    const reader=request.body?.getReader()
    if (!reader) return reply(400,{error:"Current password required"})
    const decoder=new TextDecoder()
    let data="", size=0
    while (true) {
      const chunk=await reader.read()
      if (chunk.done) break
      size+=chunk.value.byteLength
      if (size>2048) { await reader.cancel(); return reply(413,{error:"Request too large"}) }
      data+=decoder.decode(chunk.value,{stream:true})
    }
    let password
    try { password=JSON.parse(data+decoder.decode()).password } catch { return reply(400,{error:"Invalid request"}) }
    if (typeof password!=="string" || !password.length || password.length>128)
      return reply(400,{error:"Current password required"})
    const headers={apikey:service,Authorization:"Bearer "+service,"Content-Type":"application/json"}
    const check=await send(base+"/auth/v1/token?grant_type=password",{...options,method:"POST",headers,
      body:JSON.stringify({email:user.email,password})})
    if (!check.ok) return reply(check.status===429?429:403,{error:"Password verification failed"})
    const reauthenticated=await check.json()
    if (reauthenticated.user?.id!==user.id) return reply(403,{error:"Account mismatch"})
    // A reauthentication session is temporary. Local logout revokes only that session.
    const closed=await send(base+"/auth/v1/logout?scope=local",{...options,method:"POST",
      headers:{apikey:service,Authorization:"Bearer "+reauthenticated.access_token}})
    if (!closed.ok) return reply(503,{error:"Please retry account deletion"})
    for (const bucket of ["user-media","project-assets","thumbnails","generated-media","exports","profile-images"]) {
      const prefixes=[user.id]
      let requests=0
      while (prefixes.length) {
        if (++requests>100) return reply(409,{error:"Some files were removed. Retry to finish deleting this account."})
        const prefix=prefixes.pop()
        const list=await send(base+"/storage/v1/object/list/"+bucket,{...options,method:"POST",headers,
          body:JSON.stringify({prefix,limit:100,offset:0,sortBy:{column:"name",order:"asc"}})})
        if (!list.ok) return reply(503,{error:"Private storage unavailable. Retry account deletion."})
        const entries=await list.json()
        if (!Array.isArray(entries)) throw new Error("Invalid list")
        const paths=[]
        if (entries.length===100) prefixes.push(prefix)
        for (const entry of entries) {
          if (typeof entry.name!=="string" || !entry.name || entry.name.includes("/") || ["..","."].includes(entry.name))
            throw new Error("Unexpected storage path")
          const path=prefix+"/"+entry.name
          if (entry.id) paths.push(path)
          else prefixes.push(path)
        }
        if (paths.length) {
          const removed=await send(base+"/storage/v1/object/"+bucket,{...options,method:"DELETE",headers,
            body:JSON.stringify({prefixes:paths})})
          if (!removed.ok) return reply(503,{error:"Private file cleanup interrupted. Retry account deletion."})
        }
      }
    }
    const result=await send(base+"/auth/v1/admin/users/"+user.id,{...options,method:"DELETE",headers})
    if (!result.ok) return reply(409,{error:"Account deletion was interrupted. Retry to finish."})
    return reply(200,{deleted:true})
  } catch { return reply(503,{error:"Account service unavailable"}) }
}
