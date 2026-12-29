(() => {
    'use strict';

    // A single light follows the active control. Labels and hit areas never move.
    const enabled = matchMedia('(hover: hover) and (pointer: fine) and (prefers-reduced-motion: no-preference) and (forced-colors: none)');
    const selector = [
        '.home-button', '.workspace-panel__action', '.home-paths a', '.logo-open', '.guest-action', '.public-action',
        '.nav-login-cta', '.auth-btn', '.role-surface__action', '.btn', '.footer-cta',
        '.detail-btn-primary', '.detail-btn-secondary'
    ].join(',');
    const light = document.createElement('span');
    light.className = 'control-light';
    light.setAttribute('aria-hidden', 'true');
    let current;
    let frame;
    let x, y, targetX, targetY;

    function draw() {
        const done = Math.abs(targetX - x) + Math.abs(targetY - y) < .4;
        x = done ? targetX : x + (targetX - x) * .28;
        y = done ? targetY : y + (targetY - y) * .28;
        light.style.setProperty('--edge-x', x.toFixed(1) + 'px');
        light.style.setProperty('--edge-y', y.toFixed(1) + 'px');
        frame = done ? 0 : requestAnimationFrame(draw);
    }

    function rest() {
        if (!current) return;
        current = null;
        cancelAnimationFrame(frame);
        frame = 0;
        light.classList.remove('is-lit');
    }

    function track(event) {
        if (!enabled.matches || event.pointerType === 'touch') return;
        const control = event.target.closest?.(selector);
        if (!control || control.matches('input,:disabled,[aria-disabled="true"],.guest-plan__action--disabled')) {
            rest();
            return;
        }
        const rect = control.getBoundingClientRect();
        const px = Math.min(rect.width, Math.max(0, event.clientX - rect.left));
        const py = Math.min(rect.height, Math.max(0, event.clientY - rect.top));
        const dx = Math.min(px, rect.width - px);
        const dy = Math.min(py, rect.height - py);
        targetX = dx < dy ? (px < rect.width / 2 ? 0 : rect.width) : px;
        targetY = dy <= dx ? (py < rect.height / 2 ? 0 : rect.height) : py;
        if (control !== current) {
            rest();
            current = control;
            x = targetX;
            y = targetY;
            control.append(light);
            light.classList.add('is-lit');
        }
        if (!frame) frame = requestAnimationFrame(draw);
    }

    document.addEventListener('pointermove', track, {passive: true});
    document.addEventListener('pointerout', event => {
        if (current && !current.contains(event.relatedTarget)) rest();
    });
    document.addEventListener('scroll', rest, {capture: true, passive: true});
    window.addEventListener('blur', rest);
    window.addEventListener('resize', rest);
    enabled.addEventListener('change', rest);
    light.addEventListener('transitionend', () => { if (!current) light.remove(); });

    // Use the rendered destination so same-origin downloads stay unmarked.
    document.querySelectorAll('a[href^="https://"],a[href^="http://"]').forEach(link => {
        if (link.origin !== location.origin && !link.querySelector('svg,img')) link.classList.add('outbound-link');
    });
})();
