import { useEffect, useState } from "react";
import { api } from "../../api";
import { Badge, Card, ErrorBox, Loading, Notice, PageHead, Stat } from "../../components/ui";

export default function AdminLab() {
  const [lab, setLab] = useState(null);
  const [error, setError] = useState(null);
  const [note, setNote] = useState(null);

  async function refresh() {
    try {
      setLab(await api.get("/admin/lab"));
      setError(null);
    } catch (e) {
      setError(e.message);
    }
  }

  useEffect(() => {
    refresh();
    const t = setInterval(refresh, 2000);
    return () => clearInterval(t);
  }, []);

  async function post(path, body, done) {
    setNote(null);
    try {
      setLab(await api.post(path, body));
      setNote({ tone: "info", text: done });
    } catch (e) {
      setNote({ tone: "bad", text: e.message });
    }
  }

  if (error && !lab) return <ErrorBox message={error} />;
  if (!lab) return <Loading />;
  const sim = lab.simulation;
  const vulnerable = lab.mode === "VULNERABLE";

  return (
    <>
      <PageHead title="Security lab" sub="A local classroom demo of what too many requests do to a service, and how rate limiting protects it." />
      <Notice tone="warn">
        <strong>Local demo only.</strong> It attacks a small pretend resource on this computer, never real data and never other pages. It is off unless you set LAB_MODE in
        backend/.env, and the backend refuses to start with it on in production. See docs/SECURITY_LAB.md.
      </Notice>
      {!lab.enabledAtStart ? (
        <Card>
          <p><Badge tone="good">Lab is off</Badge></p>
          <p>To use it on your own computer: set <code>LAB_MODE=vulnerable</code> in <code>backend/.env</code>, restart the backend, and come back to this page.</p>
        </Card>
      ) : (
        <>
          {!lab.localRequest && <Notice tone="bad">You are not on the computer running the backend, so the lab controls are read-only.</Notice>}
          {note && <Notice tone={note.tone}>{note.text}</Notice>}
          <Card title="Mode" className={vulnerable ? "accent-alert" : "accent-teal"}>
            <div className="row">
              <div className="toggle">
                <button className={`btn ${vulnerable ? "on" : ""}`} disabled={!lab.localRequest} onClick={() => post("/admin/lab/mode", { mode: "vulnerable" }, "Switched to vulnerable: no limits.")}>Vulnerable (no protection)</button>
                <button className={`btn ${!vulnerable ? "on" : ""}`} disabled={!lab.localRequest} onClick={() => post("/admin/lab/mode", { mode: "protected" }, "Switched to protected: rate limiting on.")}>Protected (rate limiting)</button>
              </div>
              <button className="btn secondary small" disabled={!lab.localRequest} onClick={() => post("/admin/lab/reset", {}, "Counters cleared.")}>Reset counters</button>
            </div>
            <p className="muted small">
              Run the flood from a terminal on this computer: <code>{lab.howToRun}</code>. Counters below update every 2 seconds.
            </p>
          </Card>
          <div className="grid grid-4" style={{ marginTop: 18 }}>
            <Card><Stat label="Workers busy" value={`${sim.inFlight} / ${sim.capacity}`} hint={`${sim.waiting} waiting`} tone={sim.waiting > 2 ? "bad" : ""} /></Card>
            <Card><Stat label="Served (200)" value={sim.ok} tone="good" /></Card>
            <Card><Stat label="Rate limited (429)" value={sim.rateLimited} /></Card>
            <Card><Stat label="Gave up (503)" value={sim.busy} tone={sim.busy ? "bad" : ""} /></Card>
          </div>
          <Card title="Who got served">
            <div className="table-wrap">
              <table className="data">
                <thead><tr><th>Client</th><th>Requests</th><th>Served</th><th>429</th><th>503</th><th>Avg ms</th><th>p95 ms</th></tr></thead>
                <tbody>
                  {sim.clients.map((c) => (
                    <tr key={c.client}><td>{c.client}</td><td>{c.total}</td><td>{c.ok}</td><td>{c.rateLimited}</td><td>{c.busy}</td><td>{c.avgMs.toFixed(0)}</td><td>{c.p95Ms}</td></tr>
                  ))}
                </tbody>
              </table>
            </div>
            {sim.clients.length === 0 && <p className="muted">No lab traffic yet.</p>}
            <p className="muted small">In vulnerable mode the <code>legit-user</code> row shows slow or failed requests while <code>attacker</code> floods. In protected mode the attacker is rate limited and legit-user stays fast.</p>
          </Card>
        </>
      )}
    </>
  );
}
