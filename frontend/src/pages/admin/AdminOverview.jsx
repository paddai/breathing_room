import { api, useLoad } from "../../api";
import { Badge, Card, ErrorBox, Loading, Notice, PageHead, Stat } from "../../components/ui";

const load = () => api.get("/admin/overview");

export default function AdminOverview() {
  const { data: o, error, loading } = useLoad(load);
  if (loading) return <Loading />;
  if (error) return <ErrorBox message={error} />;
  return (
    <>
      <PageHead title="Administrator dashboard" sub="Accounts, sign-in activity and security at a glance. Administrators never see customers' financial data." />
      {o.administrators === 0 && <Notice tone="warn">There is no administrator account.</Notice>}
      <div className="grid grid-4">
        <Card><Stat label="Customer accounts" value={o.customers} hint={`${o.newUsersLast7Days} new in the last 7 days`} /></Card>
        <Card><Stat label="Administrators" value={o.administrators} /></Card>
        <Card><Stat label="Accounts turned off" value={o.turnedOff} tone={o.turnedOff ? "bad" : ""} /></Card>
        <Card><Stat label="Accounts using 2FA" value={`${o.twoFactorOn} of ${o.totalUsers}`} tone="good" /></Card>
      </div>
      <h3 className="section-title">Last 24 hours</h3>
      <div className="grid grid-4">
        <Card><Stat label="Successful sign-ins" value={o.successfulLoginsLast24h} tone="good" /></Card>
        <Card><Stat label="Failed sign-ins" value={o.failedLoginsLast24h} tone={o.failedLoginsLast24h > 10 ? "bad" : ""} /></Card>
        <Card><Stat label="Lockouts" value={o.lockoutsLast24h} tone={o.lockoutsLast24h ? "bad" : ""} /></Card>
        <Card><Stat label="Requests slowed (rate limit)" value={o.rateLimitedLast24h} /></Card>
      </div>
      <p className="muted" style={{ marginTop: 14 }}>
        {o.securityEventsLast24h} security events in the last 24 hours. Security lab: {o.labEnabled ? <Badge tone="warn">on (local demo)</Badge> : <Badge tone="good">off</Badge>}
      </p>
    </>
  );
}
