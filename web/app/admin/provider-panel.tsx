"use client"

import {useCallback,useEffect,useState,type FormEvent} from "react"

type Provider = "gemini" | "cloudflare" | "replicate"
type Entry = {provider_id:Provider,config:{account?:string,model?:string,enabled?:boolean}}
const labels: Record<Provider,string> = {gemini:"Gemini photo assistant",cloudflare:"Cloudflare image generation",replicate:"Replicate video generation"}

export default function AdminProviderPanel({token}:{token:string}) {
  const [selected,select]=useState<Provider>("gemini")
  const [entries,setEntries]=useState<Entry[]>([])
  const [busy,setBusy]=useState(false)
  const [message,setMessage]=useState("")
  const selectedEntry=entries.find(e=>e.provider_id===selected)
  const invoke=useCallback(async (body:Record<string,unknown>)=>{
    const res=await fetch("/api/admin/providers",{method:"POST",cache:"no-store",headers:{
      Authorization:"Bearer "+token,"Content-Type":"application/json"},body:JSON.stringify(body)})
    const result=await res.json()
    if(!res.ok)throw Error(result.error || "Provider request failed")
    return result
  },[token])
  const refresh=useCallback(async()=>setEntries((await invoke({action:"admin-list"})).providers),[invoke])
  useEffect(()=>{refresh().catch(e=>setMessage(e.message))},[refresh])
  async function submit(event:FormEvent<HTMLFormElement>){
    event.preventDefault()
    const form=event.currentTarget
    const data=new FormData(form)
    const credential=form.elements.namedItem("credential") as HTMLInputElement
    const key=credential.value.trim()
    credential.value=""
    setBusy(true)
    try {
      await invoke({action:"admin-save",provider:selected,key,account:data.get("account"),model:data.get("model"),
        enablePaidVideo:data.get("paid")==="on"})
      await refresh()
      setMessage("Credential verified and saved.")
    }catch(e){setMessage(e instanceof Error ? e.message:"Save failed")}finally{setBusy(false)}
  }
  async function remove(){
    if(!window.confirm("Remove this credential for all studio users?"))return
    setBusy(true)
    try{await invoke({action:"admin-remove",provider:selected});await refresh();setMessage("Credential removed.")}
    catch(e){setMessage(e instanceof Error?e.message:"Remove failed")}finally{setBusy(false)}
  }
  return <section><h2>Studio AI providers</h2>
    <label>Service <select value={selected} disabled={busy} onChange={e=>{select(e.target.value as Provider);setMessage("")}}>
      {Object.entries(labels).map(([id,label])=><option value={id} key={id}>{label}</option>)}</select></label>
    <p>{selectedEntry ? "Credential configured" : "Credential required"}</p>
    <form key={selected+JSON.stringify(selectedEntry?.config)} onSubmit={submit} autoComplete="off">
      {selected==="gemini" && <label>Gemini model ID<input required name="model" defaultValue={selectedEntry?.config.model || "gemini-3.5-flash-lite"}/></label>}
      {selected==="cloudflare" && <label>Cloudflare account ID<input name="account" required pattern="[a-f0-9]{32}" defaultValue={selectedEntry?.config.account}/></label>}
      <label>{selectedEntry?"Replacement API credential":"API credential"}<input type="password" required autoComplete="new-password" name="credential" minLength={20} maxLength={200}/></label>
      {selected==="replicate" && <label><input type="checkbox" name="paid" defaultChecked={selectedEntry?.config.enabled}/>Enable billable video jobs for studio users</label>}
      <div className="actions"><button disabled={busy}>Verify and save</button>
      {selectedEntry && <button type="button" disabled={busy} onClick={remove}>Remove credential</button>}</div>
    </form><p role="status">{busy?"Contacting provider…":message}</p></section>
}
