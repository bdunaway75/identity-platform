import { BookOpen, CreditCard, FilePlus2, House, LayoutDashboard, LogIn, LogOut, Map, Server, ShieldCheck } from "lucide-react";

const icons = {
  "/app/login": LogIn,
  "/logout": LogOut,
  "/": House,
  "/home": LayoutDashboard,
  "/docs": BookOpen,
  "/roadmap": Map,
  "/clients": Server,
  "/clients/new": FilePlus2,
  "/subscriptions": CreditCard,
  "/admin": ShieldCheck,
};

export default function NavigationIcon({ to }) {
  const Icon = icons[to] ?? House;
  return <Icon className="navigation-icon" strokeWidth={1.75} aria-hidden="true" />;
}
