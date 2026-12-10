import ClientsAccessPage from "./ClientsAccessPage";
import StatusPage from "../../../shared/components/StatusPage";
import ClientRegistrySection from "../components/ClientRegistrySection.jsx";
import { useSubscription } from "../../subscriptions/context/SubscriptionContext";
import "../styles/Clients.css";

export default function Clients() {
  const { isPaid, status } = useSubscription();

  if (status === "loading") {
    return <StatusPage kicker="Checking your plan" title="Loading client access" tone="loading" message="We are checking the client tools included in your tier." />;
  }
  if (!isPaid) return <ClientsAccessPage />;

  return (
    <div className="client-registry-page sunset-page">
      <header className="client-registry-heading sunset-surface">
        <div className="client-card-kicker">Your workspace</div>
        <h1>Client registry</h1>
        <p>Manage your applications, explore their users, and review access in one place.</p>
      </header>
      <ClientRegistrySection />
    </div>
  );
}
