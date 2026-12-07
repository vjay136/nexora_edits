import assert from "node:assert/strict"
import test from "node:test"
import {transcribe} from "../functions/ai-plan/transcribe.mjs"

function audio() {
  const bytes=Buffer.alloc(44+32000)
  bytes.write("RIFF");bytes.writeUInt32LE(bytes.length-8,4);bytes.write("WAVEfmt ",8)
  bytes.writeUInt32LE(16,16);bytes.writeUInt16LE(1,20);bytes.writeUInt16LE(1,22)
  bytes.writeUInt32LE(16000,24);bytes.writeUInt32LE(32000,28);bytes.writeUInt16LE(2,32)
  bytes.writeUInt16LE(16,34);bytes.write("data",36);bytes.writeUInt32LE(32000,40)
  return bytes.toString("base64")
}

test("transcription reserves one text request, sends bounded audio and returns timed captions",async()=>{
  let reservations=0
  const payload=audio()
  const cues=[{startMs:10,endMs:720,text:"Hello"}]
  const result=await transcribe({audio:payload},async()=>({model:"gemini-test",key:"fake"}),
    async()=>{reservations++},async(path,key,body)=>{
      assert.equal(path,"gemini-test:generateContent")
      assert.equal(key,"fake")
      assert.deepEqual(body.contents[0].parts[1].inlineData,{mimeType:"audio/wav",data:payload})
      return {candidates:[{content:{parts:[{thought:true,text:"ignored"},{text:JSON.stringify({cues})}]}}]}
    })
  assert.equal(reservations,1)
  assert.deepEqual(result,{cues})
})

test("bad audio or absent credentials fail before quota or provider calls",async()=>{
  const never=()=>assert.fail("unexpected provider or quota call")
  const payload=audio()
  const bad=Buffer.from(payload,"base64");bad.writeUInt16LE(2,22)
  for(const data of [undefined,"",bad.toString("base64"),"A".repeat(641004)]) {
    await assert.rejects(transcribe({audio:data},never,never,never),e=>e.status===400)
  }
  await assert.rejects(transcribe({audio:payload},async()=>null,never,never),e=>e.status===409)
})

test("rejects unsafe caption timings, overlapping and unreadable output; silence is allowed",async()=>{
  const run=cues=>transcribe({audio:audio()},async()=>({model:"m",key:"fake"}),async()=>{},async()=>({
    candidates:[{content:{parts:[{text:JSON.stringify({cues})}]}}]}))
  for(const cues of [[{startMs:0,endMs:1001,text:"bad"}],[{startMs:-1,endMs:1,text:"bad"}],
    [{startMs:0,endMs:100,text:"a"},{startMs:99,endMs:330,text:"b"}],[{startMs:20,endMs:20,text:"bad"}],
    [{startMs:10,endMs:80,text:""}],{}]) await assert.rejects(run(cues),e=>e.status===422)
  assert.deepEqual(await run([]),{cues:[]})
})
