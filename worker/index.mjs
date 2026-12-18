import {sign, validToken, validOrigin} from "../extension/api.mjs"

export default {
  async fetch(request, env) {
    const url = new URL(request.url)
    const reply = (status, headers={}) => new Response(null,{status,headers:{"Cache-Control":"no-store",...headers}})
    if (!validOrigin(url.origin) || url.pathname !== "/v1/check" || url.search) return reply(404)
    if (request.method !== "GET" || request.body) return reply(405)
    if (!validToken(env.NEXORA_TOKEN)) return reply(503)
    const challenge = request.headers.get("X-Nexora") || ""
    const proof = request.headers.get("X-Proof") || ""
    const [target, stamp, nonce, extra] = challenge.split("|")
    if (extra !== undefined || target !== url.href || !/^\d{10}$/.test(stamp) ||
        Math.abs(Date.now()/1000 - Number(stamp)) > 90 ||
        !/^[a-f0-9-]{36}$/.test(nonce) || !/^[a-f0-9]{64}$/.test(proof)) return reply(401)
    const encoder = new TextEncoder()
    const key = await crypto.subtle.importKey("raw",encoder.encode(env.NEXORA_TOKEN),
      {name:"HMAC",hash:"SHA-256"},false,["verify"])
    const signature = Uint8Array.from(proof.match(/../g), x=>parseInt(x,16))
    if (!await crypto.subtle.verify("HMAC",key,signature,encoder.encode("test|" + challenge))) return reply(401)
    return reply(204,{"X-Proof":await sign(env.NEXORA_TOKEN,"ok|" + challenge)})
  }
}
