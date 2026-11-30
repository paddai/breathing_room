import { useState } from "react";
import { Navigate, useNavigate } from "react-router-dom";
import { useAuth } from "../auth/authContext";
import { Field, Notice } from "../components/ui";
import TwoFactorSetup from "../components/TwoFactorSetup";

export default function LoginPage() {
  const { user, login, register, verifyCode, completeSignIn } = useAuth();
  const navigate = useNavigate();
  const [mode, setMode] = useState("signin"); // "signin" | "signup"
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState(null);
  const [fieldErrors, setFieldErrors] = useState({}); // messages that belong beside one input, e.g. { email: "..." }
  const [busy, setBusy] = useState(false);
  // After the password is accepted the server may ask for a second step:
  // { step: "code" | "enroll", challengeToken }. There is no session until that step is finished.
  const [second, setSecond] = useState(null);
  const [code, setCode] = useState("");
  const [useRecovery, setUseRecovery] = useState(false);

  if (user) return <Navigate to="/" replace />;

  const signup = mode === "signup";

  async function submit(e) {
    e.preventDefault();
    setError(null);
    setFieldErrors({});
    if (signup && password.length < 10) {
      setError("Use at least 10 characters for your password.");
      return;
    }
    setBusy(true);
    try {
      const res = await (signup ? register(email, password) : login(email, password));
      if (res.twoFactorRequired) {
        setSecond({ step: "code", challengeToken: res.challengeToken });
        setPassword("");
      } else if (res.enrollmentRequired) {
        setSecond({ step: "enroll", challengeToken: res.challengeToken });
        setPassword("");
      } else {
        navigate("/", { replace: true });
      }
    } catch (err) {
      if (err.fieldErrors) {
        setFieldErrors(err.fieldErrors);
        if (!err.fieldErrors.email && !err.fieldErrors.password) setError(err.message);
      } else {
        setError(err.message);
      }
    } finally {
      setBusy(false);
    }
  }

  function backToPassword(message) {
    setSecond(null);
    setCode("");
    setUseRecovery(false);
    setError(message || null);
  }

  async function submitCode(e) {
    e.preventDefault();
    setError(null);
    setBusy(true);
    try {
      await verifyCode(second.challengeToken, code);
      navigate("/", { replace: true });
    } catch (err) {
      // 401 means the 5-minute step expired; start again from the password
      if (err.status === 401) backToPassword(err.message);
      else setError(err.message);
      setCode("");
    } finally {
      setBusy(false);
    }
  }

  if (second) {
    return (
      <div className="auth-wrap">
        <div className="auth-card">
          <h1>{second.step === "enroll" ? "Set up two-factor sign-in" : "Two-factor sign-in"}</h1>
          {error && <Notice tone="bad">{error}</Notice>}
          {second.step === "enroll" ? (
            <>
              <Notice tone="warn">Administrator accounts must use two-factor sign-in. Set it up now to finish signing in.</Notice>
              <TwoFactorSetup
                challengeToken={second.challengeToken}
                onDone={(session) => {
                  if (session) completeSignIn(session);
                  navigate("/", { replace: true });
                }}
                onCancel={() => backToPassword()}
              />
            </>
          ) : (
            <form onSubmit={submitCode} className="grid">
              <p className="page-sub">
                {useRecovery ? "Enter one of your saved recovery codes. Each works once." : "Open your authenticator app and enter the 6-digit code."}
              </p>
              <Field label={useRecovery ? "Recovery code" : "6-digit code"}>
                <input
                  autoFocus
                  inputMode={useRecovery ? "text" : "numeric"}
                  autoComplete="one-time-code"
                  value={code}
                  onChange={(e) => setCode(e.target.value)}
                  placeholder={useRecovery ? "XXXXX-XXXXX" : "123456"}
                  required
                />
              </Field>
              <button className="btn" type="submit" disabled={busy}>
                {busy ? "Checking..." : "Verify and sign in"}
              </button>
              <div className="row between">
                <button type="button" className="btn secondary small" onClick={() => { setUseRecovery(!useRecovery); setCode(""); setError(null); }}>
                  {useRecovery ? "Use my authenticator app" : "Use a recovery code"}
                </button>
                <button type="button" className="btn secondary small" onClick={() => backToPassword()}>
                  Start over
                </button>
              </div>
            </form>
          )}
        </div>
      </div>
    );
  }

  return (
    <div className="auth-wrap">
      <div className="auth-card">
        <h1>Breathing Room</h1>
        <p className="page-sub">From paycheck pressure to financial clarity.</p>

        <div className="toggle" style={{ marginTop: 18 }}>
          <button type="button" className={`btn ${!signup ? "on" : ""}`} onClick={() => { setMode("signin"); setError(null); setFieldErrors({}); }}>
            Sign in
          </button>
          <button type="button" className={`btn ${signup ? "on" : ""}`} onClick={() => { setMode("signup"); setError(null); setFieldErrors({}); }}>
            Create account
          </button>
        </div>

        {error && <Notice tone="bad">{error}</Notice>}

        <form onSubmit={submit} className="grid">
          <Field label="Email" error={fieldErrors.email}>
            <input
              type="email"
              autoComplete="email"
              value={email}
              onChange={(e) => { setEmail(e.target.value); if (fieldErrors.email) setFieldErrors({ ...fieldErrors, email: undefined }); }}
              aria-invalid={fieldErrors.email ? "true" : undefined}
              required
            />
          </Field>
          {signup && fieldErrors.email && fieldErrors.email.includes("already exists") && (
            <button type="button" className="btn secondary small" onClick={() => { setMode("signin"); setFieldErrors({}); setError(null); }}>
              Go to sign in with this email
            </button>
          )}
          <Field label="Password" error={fieldErrors.password} hint={signup ? "At least 10 characters. A short phrase only you would know works well." : undefined}>
            <input
              type="password"
              autoComplete={signup ? "new-password" : "current-password"}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              required
            />
          </Field>
          <button className="btn" type="submit" disabled={busy}>
            {busy ? "One moment..." : signup ? "Create account" : "Sign in"}
          </button>
        </form>

        <p className="disclaimer">
          Your numbers are private to your account, and your password is stored only as a one-way hash. Breathing Room is an educational
          planning tool, not financial, tax, or investment advice.
        </p>
      </div>
    </div>
  );
}
