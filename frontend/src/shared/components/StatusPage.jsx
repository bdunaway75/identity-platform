import "../styles/StatusPage.css";

export default function StatusPage({ kicker, title, message, tone = "success", children }) {
  return (
    <div className="status-page sunset-page">
      <section className="status-card sunset-surface" data-tone={tone}>
        <div className="status-icon" aria-hidden="true"><svg viewBox="0 0 24 24" fill="none">
          {tone === "access" ? <><rect x="5" y="10" width="14" height="11" rx="3"/><path d="M8 10V7a4 4 0 0 1 8 0v3M12 15v2"/></> : tone === "cancel" ? <path d="m8 8 8 8M16 8l-8 8"/> : tone === "loading" ? <path d="M12 3a9 9 0 1 1-9 9"/> : <path d="m6 12 4 4 8-8"/>}
        </svg></div>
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
