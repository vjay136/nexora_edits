"use client"

import {useEffect,useState,type FormEvent} from "react"

type Ticket={id:string,subject:string,message:string,reply:string|null,created_at:string,resolved_at:string|null}
type Notice={id:string,title:string,body:string,read_at:string|null}
type Props={base:string,apiKey:string,token:string,operator:boolean}

export default function SupportPanel(props:Props) {
  const [open,setOpen]=useState(false)
  return <section className="support"><button type="button" aria-expanded={open} onClick={()=>setOpen(!open)}>
    {props.operator?"Support inbox":"Support and notifications"}</button>
    {open && <Inbox {...props}/>}</section>
}

function Inbox({base,apiKey,token,operator}:Props) {
  const [tickets,setTickets]=useState<Ticket[]>([]),[notices,setNotices]=useState<Notice[]>([])
  const [page,setPage]=useState(0),[more,setMore]=useState(false)
  const [busy,setBusy]=useState(false),[status,setStatus]=useState("")
  const [answer,setAnswer]=useState<string|null>(null)
  const [request,setRequest]=useState<{signature:string,id:string}|null>(null)

  async function api(path:string,method:string,body?:unknown) {
    const res=await fetch(base+"/rest/v1/"+path,{method,cache:"no-store",headers:{apikey:apiKey,
      Authorization:"Bearer "+token,"Content-Type":"application/json"},body:body===undefined?undefined:JSON.stringify(body)})
    const raw=await res.text()
    const parsed=raw?JSON.parse(raw):null
    if(!res.ok)throw Error(parsed?.message || "Support request failed")
    return parsed
  }
  async function load(index:number) {
    const result=await api("rpc/studio_support_list","POST",{as_operator:operator,page_offset:index*20})
    const rows:Ticket[]=result.tickets
    const recent:Notice[]=operator?[]:await api("notifications?select=id,title,body,read_at&order=created_at.desc&limit=20","GET")
    setTickets(rows.slice(0,20));setNotices(recent);setMore(rows.length>20);setPage(index)
  }
  async function run(work:()=>Promise<void>) {
    setBusy(true);setStatus("")
    try{await work()}catch(e){setStatus(e instanceof Error?e.message:"Request failed")}finally{setBusy(false)}
  }
  useEffect(()=>{void run(()=>load(0))},[token,operator])
  async function submit(event:FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form=event.currentTarget,data=new FormData(form)
    const subject=String(data.get("subject")).trim(),message=String(data.get("message")).trim()
    if(!subject || !message){setStatus("Enter a subject and message.");return}
    const signature=JSON.stringify([subject,message])
    const id=request?.signature===signature?request.id:crypto.randomUUID()
    setRequest({signature,id})
    await run(async()=>{
      await api("rpc/studio_support_submit","POST",{request_id:id,subject,message})
      form.reset();setRequest(null);await load(0);setStatus("Support request sent.")
    })
  }
  async function resolve(event:FormEvent<HTMLFormElement>,id:string) {
    event.preventDefault()
    const response=String(new FormData(event.currentTarget).get("response")).trim()
    if(!response){setStatus("Enter a response.");return}
    await run(async()=>{
      await api("rpc/studio_support_resolve","POST",{ticket_id:id,response})
      setAnswer(null);await load(page);setStatus("Response sent.")
    })
  }
  return <div>
    {!operator && <><h3>New support request</h3><form onSubmit={submit}>
      <label>Subject<input name="subject" required maxLength={120}/></label>
      <label>Message<textarea name="message" required maxLength={2400} rows={4}/></label>
      <button disabled={busy}>Send request</button>
    </form><h3>Notifications</h3>
    {!notices.length?<p>No notifications.</p>:<ul>{notices.map(n=><li key={n.id}><div><strong>{n.title}</strong><p>{n.body}</p></div>
      {!n.read_at && <button disabled={busy} onClick={()=>run(async()=>{await api("notifications?id=eq."+encodeURIComponent(n.id),"PATCH",{read_at:new Date().toISOString()});await load(page)})}>Mark read</button>}</li>)}</ul>}</>}
    <h3>{operator?"User requests":"Your requests"}</h3>
    {!tickets.length?<p>No support requests on this page.</p>:<ul>{tickets.map(t=><li key={t.id}><article>
      <strong>{t.subject}</strong><p>{t.message}</p><small>{new Date(t.created_at).toLocaleString()} · {t.resolved_at?"Resolved":"Open"}</small>
      {t.reply && <p><strong>Reply</strong><br/>{t.reply}</p>}
      {operator && !t.resolved_at && (answer===t.id?<form onSubmit={e=>resolve(e,t.id)}>
        <label>Response<textarea required name="response" rows={3} maxLength={2400}/></label>
        <div className="actions"><button disabled={busy}>Send response</button><button type="button" disabled={busy} onClick={()=>setAnswer(null)}>Cancel</button></div>
      </form>:<button disabled={busy} onClick={()=>setAnswer(t.id)}>Reply</button>)}
    </article></li>)}</ul>}
    <div className="actions">
      <button disabled={busy || page===0} onClick={()=>run(()=>load(page-1))}>Newer requests</button>
      <button disabled={busy || !more} onClick={()=>run(()=>load(page+1))}>Older requests</button>
      <button disabled={busy} onClick={()=>run(()=>load(page))}>Refresh inbox</button>
    </div><p role="status">{busy?"Updating inbox…":status}</p>
  </div>
}
