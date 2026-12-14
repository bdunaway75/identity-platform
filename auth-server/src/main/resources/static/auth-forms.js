document.querySelectorAll("form.auth-card").forEach((form) => {
    const button = form.querySelector("button[data-submitting-label]");
    const label = button.textContent;
    let submitting = false;

    form.addEventListener("submit", (event) => {
        if (event.defaultPrevented) return;
        if (submitting) {
            event.preventDefault();
            return;
        }

        submitting = true;
        form.setAttribute("aria-busy", "true");
        button.setAttribute("aria-busy", "true");
        button.textContent = button.dataset.submittingLabel;
        button.disabled = true;
    });

    window.addEventListener("pageshow", () => {
        submitting = false;
        form.removeAttribute("aria-busy");
        button.removeAttribute("aria-busy");
        button.textContent = label;
        button.disabled = false;
    });
});
