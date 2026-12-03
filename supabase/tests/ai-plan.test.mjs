import {test} from 'node:test'
import assert from 'node:assert/strict'
import {validatePlan,seal,unseal,boundedJSON} from '../functions/ai-plan/logic.mjs'

test('all five supported command types survive validation',()=>{
  const ops=[{type:'brightness',value:-0.5},{type:'contrast',value:2},{type:'saturation',value:0},
    {type:'rotate',value:-90},{type:'caption',text:'Morning'}]
  assert.deepEqual(validatePlan({operations:ops}),{operations:ops})
})
test('unsupported operations and invalid arguments fail closed',()=>{
  for(const op of [null,{type:'__proto__'},{type:'export'},{type:'contrast',value:3},{type:'brightness',value:'0.3'},
    {type:'rotate',value:0},{type:'caption',text:'a'.repeat(81)},{type:'caption',text:'a\nb'}]){
    assert.throws(()=>validatePlan({operations:[op]}))
  }
  for(const size of [0,9]) assert.throws(()=>validatePlan({operations:Array(size).fill({type:'rotate',value:90})}))
})
test('keys require the correct account and master key; repeated attachments have fresh nonces',async()=>{
  const master=btoa('a'.repeat(32))
  const first=await seal('sample','one',master)
  assert.notEqual(await seal('sample','one',master),first)
  assert.equal(await unseal(first,'one',master),'sample')
  await assert.rejects(unseal(first,'two',master))
  await assert.rejects(unseal(first,'one',btoa('b'.repeat(32))))
})
test('bounded parser rejects invalid or oversized content',async()=>{
  assert.deepEqual(await boundedJSON(new Response('{"a":1}'),7),{a:1})
  await assert.rejects(boundedJSON(new Response('{"a":1}'),6))
  await assert.rejects(boundedJSON(new Response('!'),5))
})
