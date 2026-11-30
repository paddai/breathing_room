import { useState } from "react";
import { api } from "../api";
import { Field, Notice } from "./ui";

const group = (secret) => (secret || "").replace(/(.{4})/g, "$1 ").trim();

async function copy(text, setNote) {
  try {
    await navigator.clipboard.writeText(text);
    setNote("Copied.");
  } catch {
    setNote("Could not copy. Select the text and copy it yourself.");
  }
}

// Recovery codes screen: shown once, right after 2FA is turned on.
export function RecoveryCodes({ codes, onContinue, continueLabel = "Continue" }) {
  const [saved, setSaved] = useState(false);
  const [note, setNote] = useState(null);
  const text = codes.join("\n");

  function download() {
    const url = URL.createObjectURL(new Blob([`Breathing Room recovery codes\nEach code works once.\n\n${text}\n`], { type: "text/plain" }));
    const a = document.createElement("a");
    a.href = url;
    a.download = "breathing-room-recovery-codes.txt";
    a.click();
    URL.revokeObjectURL(url);
  }

  return (
    <div className="grid">
      <Notice tone="warn">
        Save these recovery codes now. Each one works once if you lose your phone. They are shown only this one time, and we store only a scrambled
        version.
      </Notice>
      <div className="code-box">
        {codes.map((c) => (
          <code key={c}>{c}</code>
        ))}
      </div>
      <div className="row">
        <button type="button" className="btn secondary small" onClick={() => copy(text, setNote)}>
          Copy codes
        </button>
        <button type="button" className="btn secondary small" onClick={download}>
          Download as text file
        </button>
        {note && <span className="muted small">{note}</span>}
      </div>
      <label className="row">
        <input type="checkbox" checked={saved} onChange={(e) => setSaved(e.target.checked)} />
        <span>I saved these codes somewhere safe.</span>
      </label>
      <button type="button" className="btn" disabled={!saved} onClick={onContinue}>
        {continueLabel}
      </button>
    </div>
  );
}

/**
 * Sets up two-factor sign-in with an authenticator app.
 * challengeToken: set for administrators who are in the middle of signing in; empty for a customer who is already signed in.
 * onDone(session): called after the recovery codes were saved. session is set only when this finished a sign-in.
 */
export default function TwoFactorSetup({ challengeToken, onDone, onCancel }) {
  const [setup, setSetup] = useState(null);
  const [code, setCode] = useState("");
  const [error, setError] = useState(null);
  const [note, setNote] = useState(null);
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState(null);

  async function start() {
    setError(null);
    setBusy(true);
    try {
      setSetup(await api.post("/auth/2fa/setup/start", { challengeToken: challengeToken || null }));
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  async function confirm(e) {
    e.preventDefault();
    setError(null);
    if (!/^\d{6}$/.test(code.replace(/\s/g, ""))) {
      setError("Enter the 6-digit code shown in your authenticator app.");
      return;
    }
    setBusy(true);
    try {
      setResult(await api.post("/auth/2fa/setup/confirm", { challengeToken: challengeToken || null, code }));
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  if (result) {
    return <RecoveryCodes codes={result.recoveryCodes} onContinue={() => onDone(result.session)} />;
  }

  return (
    <div className="grid">
      {error && <Notice tone="bad">{error}</Notice>}
      {!setup ? (
        <>
          <p>
            Two-factor sign-in asks for a 6-digit code from an authenticator app (such as Google Authenticator, Microsoft Authenticator, Authy or
            1Password) each time you sign in, so a stolen password alone is not enough.
          </p>
          <div className="row">
            <button type="button" className="btn" onClick={start} disabled={busy}>
              {busy ? "One moment..." : "Show my setup key"}
            </button>
            {onCancel && (
              <button type="button" className="btn secondary" onClick={onCancel}>
                Cancel
              </button>
            )}
          </div>
        </>
      ) : (
        <form onSubmit={confirm} className="grid">
          <p>
            <strong>1.</strong> In your authenticator app choose "Add account", then "Enter a setup key", and type this key (spaces do not matter):
          </p>
          <div className="code-box single">
            <code>{group(setup.secret)}</code>
          </div>
          <div className="row">
            <button type="button" className="btn secondary small" onClick={() => copy(setup.secret, setNote)}>
              Copy key
            </button>
            <a className="small" href={setup.otpauthUri}>
              On a phone? Open in your authenticator app
            </a>
            {note && <span className="muted small">{note}</span>}
          </div>
          <p className="muted small">Account: {setup.account}. Time-based, 6 digits. Keep this key private; anyone with it can create your codes.</p>
          <p>
            <strong>2.</strong> Type the 6-digit code your app shows now:
          </p>
          <Field label="6-digit code">
            <input inputMode="numeric" autoComplete="one-time-code" maxLength={7} value={code} onChange={(e) => setCode(e.target.value)} placeholder="123456" />
          </Field>
          <div className="row">
            <button className="btn" type="submit" disabled={busy}>
              {busy ? "Checking..." : "Turn on two-factor sign-in"}
            </button>
            {onCancel && (
              <button type="button" className="btn secondary" onClick={onCancel}>
                Cancel
              </button>
            )}
          </div>
        </form>
      )}
    </div>
  );
}
