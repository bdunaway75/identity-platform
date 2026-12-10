const paths = {
  "/app/login": "M14 4h6v16h-6M3 12h12M10 7l5 5-5 5",
  "/logout": "M10 4H4v16h6M9 12h12M16 7l5 5-5 5",
  "/": "m3 10 9-7 9 7M5 9v11h5v-6h4v6h5V9",
  "/home": "M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h7v7h-7z",
  "/docs": "M12 6c-3-2-6-2-9-1v15c3-1 6-1 9 1m0-15c3-2 6-2 9-1v15c-3-1-6-1-9 1V6",
  "/roadmap": "M5 3v18M5 4h12l-2 4 2 4H5M10 21h10",
  "/clients": "M3 4h18v6H3zM3 14h18v6H3zM7 7h.01M7 17h.01M11 7h6M11 17h6",
  "/clients/new": "M4 4h10v16H4zM8 8h2M8 12h2M18 7v10M13 12h10",
  "/subscriptions": "M3 5h18v14H3zM3 10h18M7 15h3",
  "/admin": "m12 3 8 3v6c0 4-4 7-8 9-4-2-8-5-8-9V6l8-3Zm-4 9 3 3 5-6",
};

export default function NavigationIcon({ to }) {
  return (
    <svg className="navigation-icon" viewBox="0 0 24 24" fill="none" aria-hidden="true">
      <path d={paths[to] ?? paths["/"]} />
    </svg>
  );
}
