import { useState } from "react";
import { api, useLoad } from "../api";
import { useAuth } from "../auth/authContext";
import { Badge, Card, ErrorBox, Field, Loading, Notice } from "./ui";
import TwoFactorSetup, { RecoveryCodes } from "./TwoFactorSetup";

const loadStatus = () => api.get("/auth/2fa/status");

/** Two-factor settings for the signed-in person (Settings page for customers, Security page for administrators). */
export default function TwoFactorCard() {
  const { refreshUser } = useAuth();
  const { data: status, error, loading, reload } = useLoad(loadStatus);
  const [mode, setMode] = useState("idle"); // idle | setup | disable | codes | newcodes
  const [password, setPassword] = useState("");
  const [code, setCode] = useState("");
  const [message, setMessage] = useState(null);
  const [formError, setFormError] = useState(null);
  const [codes, setCodes] = useState(null);
  const [busy, setBusy] = useState(false);

  if (loading) return <Loading />;
  if (error) return <ErrorBox message={error} />;

  const back = () => {
    setMode("idle");
    setPassword("");
    setCode("");
    setFormError(null);
    setCodes(null);
  };

  async function finished() {
    back();
    setMessage("Two-factor sign-in is on.");
    await reload();
    try {
      await refreshUser();
    } catch {
      /* the badge will update on the next sign-in */
    }
  }

  async function disable(e) {
    e.preventDefault();
    setFormError(null);
    setBusy(true);
    try {
      await api.post("/auth/2fa/disable", { password, code });
      back();
      setMessage("Two-factor sign-in is off.");
      await reload();
      await refreshUser();
    } catch (err) {
      setFormError(err.message);
    } finally {
      setBusy(false);
    }
  }

  async function newCodes(e) {
    e.preventDefault();
    setFormError(null);
    setBusy(true);
    try {
      const res = await api.post("/auth/2fa/recovery-codes", { code });
      setCodes(res.recoveryCodes);
      setMode("codes");
      await reload();
    } catch (err) {
      setFormError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card title="Two-factor sign-in">
      <div className="row" style={{ marginBottom: 10 }}>
        {status.enabled ? <Badge tone="good">On</Badge> : <Badge tone="warn">Off</Badge>}
        {status.required && <Badge>Required for your account</Badge>}
        {status.enabled && <span className="muted small">{status.recoveryCodesLeft} recovery codes left</span>}
      </div>
      {message && <Notice>{message}</Notice>}
      {!status.serverReady && (
        <Notice tone="warn">The server has no 2FA encryption key yet. Set TWOFA_ENCRYPTION_KEY in backend/.env and restart the backend.</Notice>
      )}

      {mode === "idle" && !status.enabled && (
        <>
          <p className="muted">Add a second step at sign-in: a 6-digit code from an authenticator app.</p>
          <button type="button" className="btn" disabled={!status.serverReady} onClick={() => { setMessage(null); setMode("setup"); }}>
            Turn on two-factor sign-in
          </button>
        </>
      )}
      {mode === "setup" && <TwoFactorSetup onDone={finished} onCancel={back} />}

      {mode === "idle" && status.enabled && (
        <div className="row">
          <button type="button" className="btn secondary" onClick={() => { setMessage(null); setMode("newcodes"); }}>
            Get new recovery codes
          </button>
          {!status.required && (
            <button type="button" className="btn danger" onClick={() => { setMessage(null); setMode("disable"); }}>
              Turn off
            </button>
          )}
        </div>
      )}

      {mode === "newcodes" && (
        <form onSubmit={newCodes} className="grid">
          {formError && <Notice tone="bad">{formError}</Notice>}
          <p className="muted small">New codes replace the old ones. Enter a current code from your app to continue.</p>
          <Field label="6-digit code">
            <input inputMode="numeric" autoComplete="one-time-code" value={code} onChange={(e) => setCode(e.target.value)} />
          </Field>
          <div className="row">
            <button className="btn" disabled={busy}>Get new codes</button>
            <button type="button" className="btn secondary" onClick={back}>Cancel</button>
          </div>
        </form>
      )}
      {mode === "codes" && codes && <RecoveryCodes codes={codes} onContinue={back} continueLabel="Done" />}

      {mode === "disable" && (
        <form onSubmit={disable} className="grid">
          {formError && <Notice tone="bad">{formError}</Notice>}
          <p className="muted small">To turn off two-factor sign-in, confirm your password and a current code (or a recovery code).</p>
          <Field label="Password">
            <input type="password" autoComplete="current-password" value={password} onChange={(e) => setPassword(e.target.value)} />
          </Field>
          <Field label="Code from your app, or a recovery code">
            <input autoComplete="one-time-code" value={code} onChange={(e) => setCode(e.target.value)} />
          </Field>
          <div className="row">
            <button className="btn danger" disabled={busy}>Turn off two-factor</button>
            <button type="button" className="btn secondary" onClick={back}>Cancel</button>
          </div>
        </form>
      )}
    </Card>
  );
}
