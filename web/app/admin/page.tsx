"use client"

import Dashboard from "../dashboard"
import AdminProviderPanel from "./provider-panel"

export default function AdminPage() {
  return <main><header><strong>NEXORA EDITS</strong><a href="/">Studio home</a></header>
    <section className="admin-heading"><h1>Studio operations</h1></section>
    <Dashboard operatorPanel={token=><AdminProviderPanel token={token}/>}/></main>
}
