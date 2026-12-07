import {test} from "node:test"
import assert from "node:assert/strict"
import {assist} from "../functions/ai-plan/assist.mjs"

test("enhancement and photo understanding use metered text output only", async () => {
  for (const input of [{action:"enhance",prompt:"Forest"}, {action:"describe",prompt:"",image:"/9j/2Q=="}]) {
    let reservations=0
    const result=await assist(input,async()=>({model:"gemini-test",key:"fixture"}),async()=>{reservations++},
      async(path,key,body)=>{
        assert.deepEqual(body.generationConfig.responseModalities,["TEXT"])
        assert.equal(body.contents[0].parts.length,input.action==="describe"?2:1)
        return {candidates:[{content:{parts:[{thought:true,text:"internal"},{text:"Visible scene"}]}}]}
      })
    assert.equal(reservations,1)
    assert.deepEqual(result,{text:"Visible scene"})
  }
})
test("invalid reference and missing configuration are rejected before a provider call", async () => {
  await assert.rejects(assist({action:"describe",image:"bad"},()=>assert.fail()), /JPEG/)
  await assert.rejects(assist({action:"enhance",prompt:"Portrait"},async()=>null), /unavailable/)
})
