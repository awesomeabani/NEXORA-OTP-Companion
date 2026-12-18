import {test} from "node:test"
import assert from "node:assert/strict"
import worker from "../worker/index.mjs"
import {verify, sign} from "../extension/api.mjs"
const origin = "https://nexora-suite.fiction.workers.dev"
const token = "synthetic_only_".repeat(3)
const send = (url,init)=>worker.fetch(new Request(url,init),{NEXORA_TOKEN:token})
test("synthetic roundtrip without raw token or body",async()=>{
  assert.ok(await verify({origin,token},(url,init)=>{
    assert.ok(!JSON.stringify(init).includes(token))
    assert.equal(init.body,undefined)
    assert.equal(init.redirect,"error")
    return send(url,init)
  }))
})
test("wrong token",async()=>assert.equal(await verify({origin,token:token+"x"},send),false))
test("forged response",async()=>assert.equal(await verify({origin,token},async()=>new Response(null,{status:204})),false))
test("reject other host",async()=>assert.equal(await verify({origin:origin+".invalid",token},send),false))
test("missing proof",async()=>assert.equal((await send(origin+"/v1/check")).status,401))
test("reject data upload",async()=>assert.equal((await send(origin+"/v1/check",{method:"POST",body:"blue"})).status,405))
test("expired proof",async()=>{
  const url=origin+"/v1/check"
  const challenge=url+"|1000000000|"+crypto.randomUUID()
  assert.equal((await send(url,{headers:{"X-Nexora":challenge,"X-Proof":await sign(token,"test|"+challenge)}})).status,401)
})
