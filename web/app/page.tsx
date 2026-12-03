import Dashboard from "./dashboard"
export default function Page() {
  return <main><header><strong>NEXORA EDITS</strong><a href="#dashboard">Project dashboard</a></header>
    <section className="hero"><p>Android editing studio</p><h1>One Studio.<br/>Infinite Creativity.</h1>
      <p>Adjust color, add captions, and assemble clips on your device. Open your dashboard to view projects saved to your account.</p>
      <a className="button" href="#dashboard">View my projects</a></section><Dashboard/></main>
}
