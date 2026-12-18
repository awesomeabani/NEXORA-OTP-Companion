import {validOrigin,validToken,verify} from "./api.mjs"

const $ = selector => document.querySelector(selector)
const status = $("output")
const db = await new Promise((resolve,reject) => {
  const request = indexedDB.open("nexora",1)
  request.onupgradeneeded = () => request.result.createObjectStore("settings")
  request.onsuccess = () => resolve(request.result)
  request.onerror = reject
})
function record(value) {
  return new Promise((resolve,reject) => {
    const tx = db.transaction("settings",value ? "readwrite":"readonly")
    const store = tx.objectStore("settings")
    const req = value ? store.put(value,"verified") : store.get("verified")
    tx.oncomplete = () => resolve(req.result)
    tx.onabort = reject
  })
}
async function persist(config) {
  const key = await crypto.subtle.generateKey({name:"AES-GCM",length:256},false,["encrypt","decrypt"])
  const iv = crypto.getRandomValues(new Uint8Array(12))
  const data = new TextEncoder().encode(JSON.stringify(config))
  const sealed = await crypto.subtle.encrypt({name:"AES-GCM",iv},key,data)
  await record({key,iv,sealed})
}
async function load() {
  const item = await record()
  if (!item) return null
  const plain = await crypto.subtle.decrypt({name:"AES-GCM",iv:item.iv},item.key,item.sealed)
  return JSON.parse(new TextDecoder().decode(plain))
}
let saved
function display(locked) {
  $("section").hidden = $("#save").hidden = locked
  $("#unlock").hidden = true
  $("#url").value = saved?.origin || ""
  $("#token").value = ""
  status.value = locked ? "Verified • Settings saved" : "Enter your Worker URL and token"
}
$("#menu").onclick = () => { $("#unlock").hidden = !$("#unlock").hidden }
$("#unlock").onclick = () => display(false)
async function check(write) {
  const config = $("section").hidden ? saved : {
    origin:$("#url").value.trim().replace(/\/$/,""), token:$("#token").value.trim()
  }
  if (!validOrigin(config.origin) || !validToken(config.token)) {
    status.value = "Check Worker URL and token (32–128 characters)"
    return
  }
  const busy = value => document.querySelectorAll("input,button").forEach(el=>el.disabled=value)
  busy(true)
  try {
    if (!await chrome.permissions.request({origins:[config.origin+"/*"]})) {
      status.value="Site permission required"
      return
    }
    status.value="Checking…"
    if (!await verify(config)) { status.value="Verification failed"; return }
    if (!write) { status.value="Connected"; return }
    await persist(config)
    saved=config
    display(true)
  } catch { status.value="Connection or save failed" }
  finally { busy(false) }
}
$("#test").onclick=()=>check(false)
$("#save").onclick=()=>check(true)
try { saved=await load(); display(Boolean(saved)) }
catch { status.value="Cannot read settings. Verify again." }
