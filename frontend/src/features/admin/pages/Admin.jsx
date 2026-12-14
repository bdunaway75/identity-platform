import { useSubscription } from "../../subscriptions/context/SubscriptionContext";
import StatusPage from "../../../shared/components/StatusPage";
import { Navigate } from "react-router-dom";
import AdminTiers from "../components/AdminTiers";
import "../styles/Admin.css";

export default function Admin() {
  const { isAdmin, status } = useSubscription();

  if (status === "loading") {
    return <StatusPage kicker="Administration" title="Loading your workspace" tone="loading" />;
  }

  if (!isAdmin) {
    return <Navigate to="/home" replace />;
  }

  return (
    <div className="admin-page sunset-page">
      <header className="sunset-heading sunset-surface">
        <div className="admin-kicker">Administration</div>
        <h1>Admin dashboard</h1>
        <p>Manage your platform's subscription plans.</p>
      </header>
      <AdminTiers />
    </div>
  );
}
