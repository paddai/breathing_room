import { useState } from "react";
import { api, useLoad } from "../../api";
import { Badge, Card, ErrorBox, Loading, Notice, PageHead } from "../../components/ui";

const load = () => api.get("/admin/users");

export default function AdminUsers() {
  const { data: users, error, loading, reload } = useLoad(load);
  const [message, setMessage] = useState(null);
  const [busyId, setBusyId] = useState(null);

  async function act(user, action, ask, done) {
    if (!window.confirm(ask)) return;
    setBusyId(user.id);
    setMessage(null);
    try {
      await api.post(`/admin/users/${user.id}/${action}`);
      setMessage({ tone: "info", text: done });
      await reload();
    } catch (e) {
      setMessage({ tone: "bad", text: e.message });
    } finally {
      setBusyId(null);
    }
  }

  if (loading) return <Loading />;
  if (error) return <ErrorBox message={error} />;
  return (
    <>
      <PageHead title="User accounts" sub="Account information only. You can turn a customer account off or on, or reset its two-factor sign-in." />
      {message && <Notice tone={message.tone}>{message.text}</Notice>}
      <Card>
        <div className="table-wrap">
          <table className="data">
            <thead>
              <tr><th>Email</th><th>Role</th><th>Status</th><th>2FA</th><th>Created</th><th>Last sign-in</th><th></th></tr>
            </thead>
            <tbody>
              {users.map((u) => {
                const admin = u.role === "ADMIN";
                return (
                  <tr key={u.id}>
                    <td>{u.email}{u.displayName ? <span className="muted"> ({u.displayName})</span> : null}</td>
                    <td><Badge tone={admin ? "warn" : "neutral"}>{u.role}</Badge></td>
                    <td>{u.enabled ? <Badge tone="good">Active</Badge> : <Badge tone="bad">Turned off</Badge>}</td>
                    <td>{u.twoFactorEnabled ? <Badge tone="good">On</Badge> : <Badge>Off</Badge>}</td>
                    <td>{u.createdAt?.slice(0, 10)}</td>
                    <td>{u.lastLoginAt || "never"}</td>
                    <td className="actions">
                      {admin ? (
                        <span className="muted small">protected</span>
                      ) : (
                        <>
                          {u.enabled ? (
                            <button className="btn danger small" disabled={busyId === u.id} onClick={() => act(u, "disable", `Turn off ${u.email}? They will not be able to sign in.`, "Account turned off.")}>Turn off</button>
                          ) : (
                            <button className="btn secondary small" disabled={busyId === u.id} onClick={() => act(u, "enable", `Turn ${u.email} back on?`, "Account turned on.")}>Turn on</button>
                          )}
                          {u.twoFactorEnabled && (
                            <button className="btn secondary small" disabled={busyId === u.id} onClick={() => act(u, "reset-2fa", `Reset two-factor sign-in for ${u.email}? Only do this after you have confirmed who they are.`, "Two-factor reset.")}>Reset 2FA</button>
                          )}
                        </>
                      )}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
        {users.length === 0 && <p className="muted">No accounts yet.</p>}
      </Card>
    </>
  );
}
