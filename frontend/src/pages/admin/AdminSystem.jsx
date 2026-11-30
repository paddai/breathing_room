import { useState } from "react";
import { api, useLoad } from "../../api";
import TwoFactorCard from "../../components/TwoFactorCard";
import { Badge, Card, ErrorBox, Loading, Notice, PageHead, Stat } from "../../components/ui";

const load = () => api.get("/admin/system");
const yes = (v, good = "Yes", bad = "No") => (v ? <Badge tone="good">{good}</Badge> : <Badge tone="bad">{bad}</Badge>);

export function RequestChart({ minutes }) {
  const max = Math.max(1, ...minutes.map((m) => m.requests));
  return (
    <div className="minibars" role="img" aria-label="Requests per minute, last 15 minutes">
      {minutes.map((m) => (
        <div key={m.minuteStartEpochSeconds} className="minibar" title={`${m.requests} requests, ${m.rateLimited} slowed, ${m.serverErrors} server errors`}>
          <span className={m.rateLimited ? "warn" : ""} style={{ height: `${(m.requests / max) * 100}%` }} />
        </div>
      ))}
    </div>
  );
}

const uptime = (s) => (s >= 3600 ? `${Math.floor(s / 3600)} h ${Math.floor((s % 3600) / 60)} min` : `${Math.floor(s / 60)} min`);

export default function AdminSystem() {
  const { data: s, error, loading, reload } = useLoad(load);
  const [test, setTest] = useState(null);
  const [testing, setTesting] = useState(false);

  async function testAi() {
    setTesting(true);
    try {
      setTest(await api.post("/admin/system/test-ai"));
    } catch (e) {
      setTest({ ok: false, message: e.message });
    } finally {
      setTesting(false);
    }
  }

  if (loading) return <Loading />;
  if (error) return <ErrorBox message={error} />;
  const sec = s.security;
  return (
    <>
      <PageHead title="System & API status" sub="Health of the backend, database, AI connection and request traffic.">
        <button className="btn secondary small" onClick={reload}>Refresh</button>
      </PageHead>
      <div className="grid grid-4">
        <Card><Stat label="Database" value={s.database.ok ? "Online" : "Down"} tone={s.database.ok ? "good" : "bad"} hint={`${s.database.millis} ms, ${s.database.users} accounts`} /></Card>
        <Card><Stat label="Uptime" value={uptime(s.uptimeSeconds)} hint={`Java ${s.javaVersion}`} /></Card>
        <Card><Stat label="Memory" value={`${s.memoryUsedMb} MB`} hint={`of ${s.memoryMaxMb} MB`} /></Card>
        <Card><Stat label="Average response" value={`${s.requests.avgMillis.toFixed(1)} ms`} hint={`${s.requests.total} requests since start`} /></Card>
      </div>

      <div className="grid grid-2" style={{ marginTop: 18 }}>
        <Card title="Requests per minute (last 15 minutes)">
          <RequestChart minutes={s.requests.lastMinutes} />
          <p className="muted small">
            {s.requests.rateLimited} slowed by rate limiting, {s.requests.clientErrors} client errors, {s.requests.serverErrors} server errors since start.
          </p>
        </Card>
        <Card title="AI connection">
          <p>Provider: <strong>{s.ai.provider || "none"}</strong>{s.ai.model ? ` (${s.ai.model})` : ""}. Key set: {yes(s.ai.keyConfigured)}</p>
          <button className="btn secondary small" onClick={testAi} disabled={testing}>{testing ? "Testing..." : "Test AI connection"}</button>
          {test && <Notice tone={test.ok ? "info" : "warn"}>{test.message}</Notice>}
        </Card>
      </div>

      <Card title="Security settings (on or off only - no secret values are shown)" className="accent-teal">
        <div className="table-wrap">
          <table className="data">
            <tbody>
              <tr><td>Token signing secret set</td><td>{yes(sec.jwtSecretSet)}</td></tr>
              <tr><td>2FA encryption key ready</td><td>{yes(sec.twoFactorKeyReady)}</td></tr>
              <tr><td>2FA required for customers</td><td>{sec.requireTwoFactorForCustomers ? <Badge tone="good">Required</Badge> : <Badge>Optional</Badge>}</td></tr>
              <tr><td>Rate limiting</td><td>{yes(sec.rateLimitEnabled, "On", "Off")} <span className="muted small">{sec.apiRequestsPerMinute}/min pages, {sec.authRequestsPerMinute}/min sign-in</span></td></tr>
              <tr><td>Security log kept for</td><td>{sec.eventRetentionDays} days</td></tr>
              <tr><td>Security lab</td><td>{s.labMode === "OFF" ? <Badge tone="good">Off</Badge> : <Badge tone="warn">{s.labMode}</Badge>}</td></tr>
            </tbody>
          </table>
        </div>
      </Card>
      <TwoFactorCard />
    </>
  );
}
