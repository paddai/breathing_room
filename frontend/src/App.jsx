import { useEffect, useState } from "react";
import { BrowserRouter, Navigate, NavLink, Route, Routes } from "react-router-dom";
import AuthProvider from "./auth/AuthProvider";
import { useAuth } from "./auth/authContext";
import Avatar from "./components/Avatar";
import Dashboard from "./pages/Dashboard";
import PaycheckForm from "./pages/PaycheckForm";
import ExpenseForm from "./pages/ExpenseForm";
import DebtForm from "./pages/DebtForm";
import DebtComparison from "./pages/DebtComparison";
import RecommendationScreen from "./pages/RecommendationScreen";
import GoalsPage from "./pages/GoalsPage";
import AdvisorPage from "./pages/AdvisorPage";
import SettingsPage from "./pages/SettingsPage";
import ProfilePage from "./pages/ProfilePage";
import LoginPage from "./pages/LoginPage";
import AdminOverview from "./pages/admin/AdminOverview";
import AdminUsers from "./pages/admin/AdminUsers";
import AdminEvents from "./pages/admin/AdminEvents";
import AdminSystem from "./pages/admin/AdminSystem";
import AdminLab from "./pages/admin/AdminLab";
import { Card, PageHead } from "./components/ui";

const NAV = [
  ["/", "Dashboard"],
  ["/paycheck", "Paycheck"],
  ["/expenses", "Budget & Expenses"],
  ["/debts", "Debts"],
  ["/debt-comparison", "Debt Payoff"],
  ["/recommendation", "401(k) vs Debt"],
  ["/goals", "Goals"],
  ["/advisor", "Advisor"],
  ["/profile", "Profile"],
  ["/settings", "Settings"],
];

const ADMIN_NAV = [
  ["/admin", "Overview"],
  ["/admin/users", "User accounts"],
  ["/admin/login-activity", "Login activity"],
  ["/admin/security-events", "Security events"],
  ["/admin/system", "System & API status"],
  ["/admin/lab", "Security lab"],
];

// Shown to a customer who types an /admin address. The server refuses them too (403); this page is only the friendly face of that.
function AccessDenied() {
  return (
    <>
      <PageHead title="Administrators only" sub="This area is not available to your account." />
      <Card>
        <p>Your account does not have permission to open this page. Your own budget pages are still available from the menu.</p>
        <NavLink className="btn" to="/">Back to my dashboard</NavLink>
      </Card>
    </>
  );
}

function Shell() {
  const { user, isAdmin, profile, avatarUrl, logout } = useAuth();
  const [apiStatus, setApiStatus] = useState("checking");

  useEffect(() => {
    fetch("/api/health")
      .then((r) => setApiStatus(r.ok ? "online" : "offline"))
      .catch(() => setApiStatus("offline"));
  }, []);

  // Not signed in: only the login page exists
  if (!user) {
    return (
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="*" element={<Navigate to="/login" replace />} />
      </Routes>
    );
  }

  const shownName = profile?.displayName || user.email;
  const nav = isAdmin ? ADMIN_NAV : NAV;

  return (
    <div className="shell">
      <aside className="sidebar">
        <div className="brand">
          <strong>Breathing Room</strong>
          <span>{isAdmin ? "Administrator console" : "From paycheck pressure to financial clarity"}</span>
        </div>

        {isAdmin ? (
          <div className="user-badge">
            <Avatar url={null} name={user.email} size={40} />
            <div className="who">
              <strong>{user.email}</strong>
              <span>Administrator</span>
            </div>
          </div>
        ) : (
          <NavLink to="/profile" className="user-badge" title="Open your profile">
            <Avatar url={avatarUrl} name={shownName} size={40} />
            <div className="who">
              <strong>{shownName}</strong>
              <span>View profile</span>
            </div>
          </NavLink>
        )}
        <button type="button" className="signout-btn" onClick={logout}>
          Sign out
        </button>

        <nav>
          {nav.map(([to, label]) => (
            <NavLink key={to} to={to} end={to === "/" || to === "/admin"} className={({ isActive }) => "nav-link" + (isActive ? " active" : "")}>
              {label}
            </NavLink>
          ))}
        </nav>
        <div className="sidebar-foot">
          <span className={`dot ${apiStatus}`} />
          API {apiStatus}
        </div>
      </aside>

      <main className="content">
        {isAdmin ? (
          // Administrator view: only admin pages. Customer addresses send an administrator to the admin dashboard.
          <Routes>
            <Route path="/admin" element={<AdminOverview />} />
            <Route path="/admin/users" element={<AdminUsers />} />
            <Route path="/admin/login-activity" element={<AdminEvents kind="login" />} />
            <Route path="/admin/security-events" element={<AdminEvents kind="security" />} />
            <Route path="/admin/system" element={<AdminSystem />} />
            <Route path="/admin/lab" element={<AdminLab />} />
            <Route path="*" element={<Navigate to="/admin" replace />} />
          </Routes>
        ) : (
          // Customer view: the existing pages. /admin addresses show the access-denied page.
          <Routes>
            <Route path="/" element={<Dashboard />} />
            <Route path="/paycheck" element={<PaycheckForm />} />
            <Route path="/expenses" element={<ExpenseForm />} />
            <Route path="/debts" element={<DebtForm />} />
            <Route path="/debt-comparison" element={<DebtComparison />} />
            <Route path="/recommendation" element={<RecommendationScreen />} />
            <Route path="/goals" element={<GoalsPage />} />
            <Route path="/advisor" element={<AdvisorPage />} />
            <Route path="/profile" element={<ProfilePage />} />
            <Route path="/settings" element={<SettingsPage />} />
            <Route path="/admin/*" element={<AccessDenied />} />
            <Route path="/login" element={<Navigate to="/" replace />} />
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        )}
      </main>
    </div>
  );
}

export default function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <Shell />
      </AuthProvider>
    </BrowserRouter>
  );
}
