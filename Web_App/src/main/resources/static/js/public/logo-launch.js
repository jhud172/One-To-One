// Keep Three.js, the model and its poster off the initial page request.
(() => {
    const src = document.currentScript?.dataset.experience;
    const root = document.querySelector('[data-logo-experience]');
    const button = root?.querySelector('[data-logo-open]');
    if (!src || !button) return;

    const label = button.querySelector('span');
    const original = label.textContent;
    const status = root.querySelector('[data-logo-status]');
    button.closest('.logo-launch').hidden = false;

    function launch() {
        if (button.hasAttribute('aria-busy')) return;
        button.setAttribute('aria-busy', 'true');
        status.textContent = label.textContent = root.dataset.statusLoading;
        const source = root.querySelector('source[data-srcset]');
        const poster = root.querySelector('[data-logo-poster]');
        source.srcset = source.dataset.srcset;
        poster.src = poster.dataset.src;
        const script = document.createElement('script');
        script.src = src;
        const reset = () => {
            label.textContent = original;
            button.removeAttribute('aria-busy');
        };
        script.addEventListener('load', () => {
            reset();
            button.removeEventListener('click', launch);
        }, { once: true });
        script.addEventListener('error', () => {
            reset();
            script.remove();
            status.textContent = root.dataset.statusFallback;
            // The working programme example stays available even on a failed download.
            document.getElementById('platform-preview')?.scrollIntoView({ block: 'start' });
        }, { once: true });
        document.head.append(script);
    }

    button.addEventListener('click', launch);
})();
