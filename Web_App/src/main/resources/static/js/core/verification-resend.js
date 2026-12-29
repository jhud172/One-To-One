(function () {
    "use strict";

    document.querySelector("[data-verification-error]")?.focus();

    const resendForms = document.querySelectorAll("[data-verification-resend-form]");
    if (!resendForms.length) {
        return;
    }

    resendForms.forEach((form) => {
        const button = form.querySelector("[data-verification-resend-button]");
        const label = form.querySelector("[data-verification-resend-label]");
        const countdown = form.querySelector("[data-verification-resend-countdown]");
        const baseLabel = form.dataset.baseLabel || "Resend code";
        let remaining = Number.parseInt(form.dataset.cooldownSeconds || "0", 10);
        if (!Number.isFinite(remaining) || remaining < 0) {
            remaining = 0;
        }

        // Background tabs throttle intervals. Use the server's remaining time as a deadline.
        const deadline = Date.now() + remaining * 1000;
        let submitting = false;
        let timer;
        const render = () => {
            remaining = Math.max(0, Math.ceil((deadline - Date.now()) / 1000));
            if (!remaining) window.clearInterval(timer);
            if (label) {
                label.textContent = baseLabel;
            }

            if (countdown) {
                countdown.hidden = remaining <= 0;
                countdown.textContent = remaining > 0 ? remaining + "s" : "";
            }

            if (button) {
                button.disabled = submitting || remaining > 0;
                button.classList.toggle("is-disabled", remaining > 0);
            }
        };

        if (remaining) timer = window.setInterval(render, 1000);
        document.addEventListener("visibilitychange", render);
        window.addEventListener("pageshow", () => {
            submitting = false;
            form.removeAttribute("aria-busy");
            render();
        });
        render();

        form.addEventListener("submit", (event) => {
            if (remaining > 0 || submitting) {
                event.preventDefault();
                return;
            }
            submitting = true;
            render();
            form.setAttribute("aria-busy", "true");
        });
    });
})();
