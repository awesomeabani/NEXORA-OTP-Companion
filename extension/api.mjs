export const validOrigin = value => /^https:\/\/nexora-suite\.[a-z0-9-]{1,63}\.workers\.dev$/.test(value)
export const validToken = token => /^[A-Za-z0-9_-]{32,128}$/.test(token)
export async function sign(token, message) {
  const enc = new TextEncoder()
  const key = await crypto.subtle.importKey("raw", enc.encode(token), {name:"HMAC",hash:"SHA-256"}, false, ["sign"])
  const bytes = await crypto.subtle.sign("HMAC", key, enc.encode(message))
  return Array.from(new Uint8Array(bytes), x => x.toString(16).padStart(2,"0")).join("")
}
export async function verify({origin,token}, send = fetch) {
  if (!validOrigin(origin) || !validToken(token)) return false
  const url = origin + "/v1/check"
  const challenge = [url, Math.floor(Date.now()/1000), crypto.randomUUID()].join("|")
  const proof = await sign(token,"test|" + challenge)
  const response = await send(url,{
    headers:{"X-Nexora":challenge,"X-Proof":proof}, credentials:"omit",
    cache:"no-store", redirect:"error", signal:AbortSignal.timeout(9000)
  })
  return response.status === 204 && response.headers.get("X-Proof") === await sign(token,"ok|" + challenge)
}
