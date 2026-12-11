import { useSubscription } from "../../subscriptions/context/SubscriptionContext";
import { useEffect, useMemo, useState } from "react";
import StatusPage from "../../../shared/components/StatusPage";
import { Navigate } from "react-router-dom";
import { fetchAdminDashboard } from "../../clients/services/platform";
import AdminTiers from "../components/AdminTiers";
import "../styles/Admin.css";

export default function Admin() {
  const { isAdmin, status } = useSubscription();
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState("");
  const [demoCodes, setDemoCodes] = useState([]);

  useEffect(() => {
    if (status !== "ready" || !isAdmin) {
      return undefined;
    }

    let isMounted = true;

    setIsLoading(true);
    setError("");

    fetchAdminDashboard()
      .then((payload) => {
        if (!isMounted) {
          return;
        }

        setDemoCodes(Array.isArray(payload?.demoCodes) ? payload.demoCodes : []);
      })
      .catch((loadError) => {
        if (!isMounted) {
          return;
        }

        setError(loadError?.message || "Unable to load admin dashboard.");
        setDemoCodes([]);
      })
      .finally(() => {
        if (isMounted) {
          setIsLoading(false);
        }
      });

    return () => {
      isMounted = false;
    };
  }, [isAdmin, status]);

  const summary = useMemo(() => {
    const totalCodes = demoCodes.length;
    const totalUses = demoCodes.reduce((sum, code) => sum + Number(code.useCount || 0), 0);
    const totalCapacity = demoCodes.reduce((sum, code) => sum + Number(code.useLimit || 0), 0);

    return {
      totalCodes,
      totalUses,
      totalCapacity,
    };
  }, [demoCodes]);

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
        <p>Manage your platform's plans and keep track of demo access.</p>
      </header>

      <div className="admin-demo-layout">
        <section className="admin-panel sunset-surface" aria-labelledby="demo-codes-title">
          <header className="admin-panel-heading">
            <div className="admin-kicker">Demo access</div>
            <h2 id="demo-codes-title">Access code activity</h2>
            <p>See how your demo invitations are being used.</p>
          </header>
          {isLoading || error || demoCodes.length === 0 ? (
            <p className="admin-empty" role={error ? "alert" : "status"}>
              {isLoading ? "Loading demo access codes..." : error || "No demo access codes yet."}
            </p>
          ) : (
            <table className="admin-code-table">
              <thead><tr><th>Access code</th><th>Used</th><th>Limit</th></tr></thead>
              <tbody>{demoCodes.map((code) => (
                <tr key={code.accessCode}><td>{code.accessCode}</td><td>{code.useCount}</td><td>{code.useLimit}</td></tr>
              ))}</tbody>
            </table>
          )}
        </section>

        <section className="admin-panel sunset-surface" aria-labelledby="demo-summary-title">
          <header className="admin-panel-heading">
            <div className="admin-kicker">At a glance</div>
            <h2 id="demo-summary-title">Demo usage</h2>
            <p>A quick overview of your access codes.</p>
          </header>
          <dl className="admin-demo-summary">
            <div><dt>Available codes</dt><dd>{isLoading ? "..." : summary.totalCodes.toLocaleString()}</dd></div>
            <div><dt>Total uses</dt><dd>{isLoading ? "..." : summary.totalUses.toLocaleString()}</dd></div>
            <div><dt>Allowed uses</dt><dd>{isLoading ? "..." : summary.totalCapacity.toLocaleString()}</dd></div>
          </dl>
        </section>
      </div>
      <AdminTiers />
    </div>
  );
}
