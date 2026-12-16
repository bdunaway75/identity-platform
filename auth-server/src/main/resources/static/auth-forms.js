(() => {
    const password = document.getElementById("password");
    const confirmation = document.getElementById("confirmPassword");
    if (!password || !confirmation) return;
    const feedback = document.getElementById("passwordMatchMessage");
    function validatePasswords() {
        const hasConfirmation = confirmation.value.length > 0;
        const matches = hasConfirmation && confirmation.value === password.value;
        const mismatch = hasConfirmation && !matches;
        confirmation.setCustomValidity(mismatch ? "Passwords do not match." : "");
        confirmation.setAttribute("aria-invalid", String(mismatch));
        [password, confirmation].forEach((input) => input.classList.toggle("auth-input-match", matches));
        confirmation.classList.toggle("auth-input-mismatch", mismatch);
        feedback.hidden = !hasConfirmation;
        feedback.dataset.match = String(matches);
        feedback.textContent = hasConfirmation ? (matches ? "Passwords match." : "Passwords do not match.") : "";
    }
    [password, confirmation].forEach((input) => {
        input.addEventListener("input", validatePasswords);
        input.addEventListener("change", validatePasswords);
    });
    password.form.addEventListener("submit", (event) => {
        validatePasswords();
        if (!password.form.reportValidity()) event.preventDefault();
    });
    validatePasswords();
})();

document.querySelectorAll("form.auth-card").forEach((form) => {
    const button = form.querySelector("button[data-submitting-label]");
    if (!button) return;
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
