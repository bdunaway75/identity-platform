import { Check, LoaderCircle, LockKeyhole, X } from "lucide-react";
import "../styles/StatusPage.css";

export default function StatusPage({ kicker, title, message, tone = "success", children }) {
  const Icon = tone === "access" ? LockKeyhole : tone === "cancel" ? X : tone === "loading" ? LoaderCircle : Check;
  return (
    <div className="status-page sunset-page">
      <section className="status-card sunset-surface" data-tone={tone}>
        <div className="status-icon"><Icon strokeWidth={1.75} aria-hidden="true" /></div>
        <div className="status-kicker">{kicker}</div>
        <h1 className="status-title">{title}</h1>
        {message ? <p className="status-copy">{message}</p> : null}
        {children}
      </section>
    </div>
  );
}

export function RedirectCountdown({ seconds, duration, label }) {
  return (
    <div className="status-redirect">
      <p className="status-redirect-copy">{label}</p>
      <div className="status-countdown" role="timer" aria-label={seconds + " seconds remaining"}>
        <span className="status-countdown-digit">{seconds}</span><span className="status-countdown-label">seconds</span>
      </div>
      <div className="status-progress-track" aria-hidden="true"><div className="status-progress-bar" style={{ width: (seconds / duration) * 100 + "%" }} /></div>
    </div>
  );
}
