import "../styles/RoadMap.css";
import { useEffect, useMemo, useState } from "react";

const ROADMAP_API_URL =
  "https://api.github.com/repos/bdunaway75/identity-platform/issues?state=open&labels=enhancement&per_page=100&sort=updated&direction=desc";

function formatUpdatedAt(value) {
  if (!value) {
    return "";
  }

  const parsedDate = new Date(value);
  if (Number.isNaN(parsedDate.getTime())) {
    return "";
  }

  return parsedDate.toLocaleDateString("en-US", {
    month: "short",
    day: "numeric",
    year: "numeric",
  });
}

function summarizeBody(body) {
  const normalizedBody = String(body ?? "")
    .replace(/\r/g, "")
    .replace(/```[\s\S]*?```/g, "")
    .replace(/^#+\s+/gm, "")
    .replace(/!\[[^\]]*]\([^)]*\)/g, "")
    .replace(/\[([^\]]+)]\([^)]*\)/g, "$1")
    .trim();

  if (!normalizedBody) {
    return "Tracked in GitHub as an upcoming enhancement for the platform.";
  }

  const [firstBlock] = normalizedBody.split(/\n\s*\n/);
  const collapsed = firstBlock.replace(/\s+/g, " ").trim();

  if (collapsed.length <= 220) {
    return collapsed;
  }

  return `${collapsed.slice(0, 217).trimEnd()}...`;
}

export default function RoadMap() {
  const [issues, setIssues] = useState([]);
  const [page, setPage] = useState(1);
  const [status, setStatus] = useState("loading");
  const [error, setError] = useState("");

  useEffect(() => {
    let isMounted = true;

    async function loadRoadMap() {
      setStatus("loading");
      setError("");

      try {
        const response = await fetch(ROADMAP_API_URL, {
          headers: {
            Accept: "application/vnd.github+json",
          },
        });

        if (!response.ok) {
          throw new Error("Unable to load upcoming enhancements from GitHub.");
        }

        const data = await response.json();
        const issuesOnly = data.filter((item) => !item.pull_request);

        if (!isMounted) {
          return;
        }

        setIssues(issuesOnly);
        setStatus("ready");
      } catch (loadError) {
        console.error("Road map lookup failed", loadError);

        if (!isMounted) {
          return;
        }

        setIssues([]);
        setError(loadError.message || "Unable to load upcoming enhancements right now.");
        setStatus("error");
      }
    }

    loadRoadMap();

    return () => {
      isMounted = false;
    };
  }, []);

  const renderedIssues = useMemo(
    () =>
      issues.map((issue) => ({
        id: issue.id,
        number: issue.number,
        title: issue.title,
        url: issue.html_url,
        comments: issue.comments ?? 0,
        labels: Array.isArray(issue.labels)
          ? issue.labels.map((label) => ({
              id: label.id ?? label.name,
              name: label.name,
              color: label.color ? `#${label.color}` : "#6e7681",
            }))
          : [],
        updatedAt: formatUpdatedAt(issue.updated_at),
        summary: summarizeBody(issue.body),
      })),
    [issues]
  );

  const pageSize = 6;
  const pageCount = Math.ceil(renderedIssues.length / pageSize);
  const visibleIssues = renderedIssues.slice((page - 1) * pageSize, page * pageSize);

  function changePage(nextPage) {
    setPage(nextPage);
    const heading = document.getElementById("roadmap-list-title");
    heading.scrollIntoView({ block: "start", behavior: "instant" });
    heading.focus({ preventScroll: true });
  }

  return (
    <div className="roadmap-page sunset-page">
      <header className="roadmap-hero sunset-surface">
        <div className="roadmap-kicker">Road map</div>
        <h1>What's next for Identity Platform</h1>
        <p>Follow the improvements taking shape, from everyday usability to stronger identity tools.</p>
        <a
          href="https://github.com/bdunaway75/identity-platform/issues?q=is%3Aissue%20state%3Aopen%20label%3Aenhancement"
          target="_blank"
          rel="noreferrer"
          className="roadmap-github-link"
        >
          Explore on GitHub <span aria-hidden="true">&#8599;</span>
        </a>
      </header>

      <section className="roadmap-work sunset-surface" aria-labelledby="roadmap-list-title" aria-busy={status === "loading"}>
        <div className="roadmap-list-toolbar">
          <div>
            <div className="roadmap-kicker">Upcoming improvements</div>
            <h2 id="roadmap-list-title" tabIndex={-1}>Planned work</h2>
          </div>
          {status === "ready" && renderedIssues.length > 0 ? (
            <span className="roadmap-list-count">
              {renderedIssues.length} open {renderedIssues.length === 1 ? "enhancement" : "enhancements"}
              <span>Recently updated first</span>
            </span>
          ) : null}
        </div>

        {status === "loading" ? (
          <div className="roadmap-state" role="status">
            <h3>Loading planned work...</h3>
            <p>Getting the latest enhancements from GitHub.</p>
          </div>
        ) : null}

        {status === "error" ? (
          <div className="roadmap-state roadmap-state-error" role="alert">
            <h3>The road map is temporarily unavailable</h3>
            <p>{error} You can still explore the issues on GitHub above.</p>
          </div>
        ) : null}

        {status === "ready" ? (
          renderedIssues.length > 0 ? (
            <>
              <div className="roadmap-issue-list">
                {visibleIssues.map((issue) => (
                  <article className="roadmap-issue-row" key={issue.id}>
                    <span className="roadmap-issue-number">#{issue.number}</span>
                    <div className="roadmap-issue-content">
                      <h3>
                        <a href={issue.url} target="_blank" rel="noreferrer" className="roadmap-issue-title">
                          {issue.title} <span aria-hidden="true">&#8599;</span>
                        </a>
                      </h3>
                      <p>{issue.summary}</p>
                      <div className="roadmap-issue-details">
                        <div className="roadmap-labels" aria-label="Issue labels">
                          {issue.labels.map((label) => (
                            <span className="roadmap-label" key={label.id} style={{ "--roadmap-label-color": label.color }}>
                              {label.name}
                            </span>
                          ))}
                        </div>
                        <div className="roadmap-issue-meta">
                          {issue.updatedAt ? <span>Updated {issue.updatedAt}</span> : null}
                          {issue.comments > 0 ? (
                            <span>{issue.comments} {issue.comments === 1 ? "comment" : "comments"}</span>
                          ) : null}
                        </div>
                      </div>
                    </div>
                  </article>
                ))}
              </div>
              {pageCount > 1 ? (
                <nav className="roadmap-pagination" aria-label="Road map pages">
                  <button type="button" disabled={page === 1} onClick={() => changePage(page - 1)}>Previous</button>
                  <span role="status">Page {page} of {pageCount}</span>
                  <button type="button" disabled={page === pageCount} onClick={() => changePage(page + 1)}>Next</button>
                </nav>
              ) : null}
            </>
          ) : (
            <div className="roadmap-state" role="status">
              <h3>You're all caught up</h3>
              <p>There are no open enhancements to show right now. Check back for new plans.</p>
            </div>
          )
        ) : null}
      </section>
    </div>
  );
}
