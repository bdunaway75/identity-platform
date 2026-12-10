import { Outlet } from "react-router-dom";
import "../styles/Clients.css";

export default function ClientWorkspace({ children = null }) {
  return (
    <div className="clients-page">
      <div className="client-shell">{children ?? <Outlet />}</div>
    </div>
  );
}
