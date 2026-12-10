import { Link } from "react-router-dom";
import StatusPage from "../../../shared/components/StatusPage";

export default function ClientsAccessPage() {
  return (
    <StatusPage kicker="Upgrade your tier" title="Connect your applications with a paid plan" tone="access" message="Upgrade to register clients, manage their users, and review access in one place.">
      <div className="status-actions"><Link className="btn btn-primary" to="/subscriptions">View subscription tiers</Link><Link className="btn btn-secondary" to="/home">Back to dashboard</Link></div>
    </StatusPage>
  );
}
