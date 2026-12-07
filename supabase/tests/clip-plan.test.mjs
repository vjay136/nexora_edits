import test from "node:test"
import assert from "node:assert/strict"
import {clipPlan,validateClipPlan} from "../functions/ai-plan/clip-plan.mjs"
test("video edits reject unsupported commands and invalid ranges",()=>{
 for(const op of [{type:"speed",value:12},{type:"eval",value:"x"},{type:"mute",value:"true"},{type:"look",value:"missing"}])
   assert.throws(()=>validateClipPlan({operations:[op]}))
 assert.deepEqual(validateClipPlan({operations:[],unsupported:["Object removal"]}).unsupported,["Object removal"])
})
test("clip assistant reserves only after a configured provider and emits validated settings",async()=>{
 let reserved=0
 const input={prompt:"Slow the selected shot",durationMs:2000}
 await assert.rejects(clipPlan(input,async()=>null,()=>reserved++,()=>{}))
 assert.equal(reserved,0)
 const plan=await clipPlan(input,async()=>({key:"test",model:"test"}),()=>reserved++,async()=>({candidates:[{content:{parts:[{text:'{"operations":[{"type":"speed","value":0.5}]}'}]}}]}))
 assert.equal(reserved,1);assert.equal(plan.operations[0].value,.5)
})
