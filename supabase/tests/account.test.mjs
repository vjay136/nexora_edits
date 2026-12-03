import assert from "node:assert/strict"
import test from "node:test"
import {deleteAccount} from "../functions/delete-account/handler.mjs"

const user={id:"12345678-1234-4123-8123-123456789abc",email:"owner@example.invalid",email_confirmed_at:"now"}
const req=()=>new Request("https://example.invalid",{method:"POST",headers:{Authorization:"Bearer sample"},body:JSON.stringify({password:"synthetic-password",user_id:"ignored"})})
test("deletion requires current password before touching files",async()=>{
  const calls=[]
  const response=await deleteAccount(req(),"https://project.invalid","fixture",async(url)=>{
    calls.push(url)
    return url.endsWith("/user")?Response.json(user):Response.json({}, {status:400})
  })
  assert.equal(response.status,403)
  assert.equal(calls.length,2)
})
test("verified owner deletion removes only owner files, including nested paths",async()=>{
  const calls=[]
  const response=await deleteAccount(req(),"https://project.invalid","fixture",async(url,opts)=>{
    calls.push([url,opts])
    if (url.endsWith("/user")) return Response.json(user)
    if (url.includes("grant_type=password")) return Response.json({user,access_token:"temp"})
    if (url.includes("/object/list/")) {
      const prefix=JSON.parse(opts.body).prefix
      assert.ok(prefix===user.id || prefix===user.id+"/folder")
      if (url.endsWith("/user-media")) return Response.json(prefix===user.id?[{name:"folder",id:null}]:[{name:"photo.jpg",id:"file"}])
      return Response.json([])
    }
    return Response.json({})
  })
  assert.equal(response.status,200)
  const removed=calls.filter(([,opts])=>opts.method==="DELETE")
  assert.equal(removed.length,2)
  assert.deepEqual(JSON.parse(removed[0][1].body),{prefixes:[user.id+"/folder/photo.jpg"]})
  assert.ok(removed[1][0].endsWith("/admin/users/"+user.id))
})
