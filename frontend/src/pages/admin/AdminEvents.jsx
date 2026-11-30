import { useCallback, useState } from "react";
import { api, useLoad } from "../../api";
import { Badge, Card, ErrorBox, Loading, PageHead } from "../../components/ui";

const TYPES = ["", "MFA_LOCKED", "MFA_ENROLLED", "MFA_DISABLED", "MFA_RESET", "RECOVERY_USED", "RATE_LIMITED", "ACCESS_DENIED", "ADMIN_ACTION", "ACCOUNT_DELETED", "ADMIN_BOOTSTRAPPED", "LAB_MODE_CHANGED"];

const tone = (t) =>
  /FAILED|LOCKED|DENIED|BLOCKED|RATE_LIMITED/.test(t) ? "bad" : /SUCCESS|ENROLLED|REGISTERED/.test(t) ? "good" : /RESET|DISABLED|ADMIN|LAB|RECOVERY|DELETED/.test(t) ? "warn" : "neutral";

/** One table for both pages: kind="login" (sign-in activity) or kind="security" (security events, with a type filter). */
export default function AdminEvents({ kind }) {
  const [type, setType] = useState("");
  const loader = useCallback(
    () => (kind === "login" ? api.get("/admin/login-activity?limit=200") : api.get(`/admin/security-events?limit=200${type ? `&type=${type}` : ""}`)),
    [kind, type]
  );
  const { data: rows, error, loading, reload } = useLoad(loader);
  const login = kind === "login";
  return (
    <>
      <PageHead
        title={login ? "Login activity" : "Security events"}
        sub={login ? "Sign-ins, failures and lockouts, newest first. No passwords or codes are ever recorded." : "Blocked requests, access denials, 2FA changes and administrator actions."}
      >
        <div className="row">
          {!login && (
            <select value={type} onChange={(e) => setType(e.target.value)} aria-label="Filter by event type">
              {TYPES.map((t) => <option key={t} value={t}>{t || "All events"}</option>)}
            </select>
          )}
          <button className="btn secondary small" onClick={reload}>Refresh</button>
        </div>
      </PageHead>
      {loading && <Loading />}
      {error && <ErrorBox message={error} />}
      {rows && (
        <Card>
          <div className="table-wrap">
            <table className="data">
              <thead><tr><th>Time</th><th>Event</th><th>Account</th><th>From</th><th>Details</th></tr></thead>
              <tbody>
                {rows.map((r) => (
                  <tr key={r.id}>
                    <td className="nowrap">{r.time}</td>
                    <td><Badge tone={tone(r.type)}>{r.type}</Badge></td>
                    <td>{r.email || "-"}</td>
                    <td>{r.ip || "-"}</td>
                    <td>{r.detail || ""}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {rows.length === 0 && <p className="muted">Nothing recorded yet.</p>}
        </Card>
      )}
    </>
  );
}
