(() => {
    'use strict';
    const controls = document.querySelector('[data-workout-view]');
    const player = controls?.closest('.session-player');
    if (!player) return;
    const exercises = [...player.querySelectorAll('.session-player__exercises > .session-exercise')];
    if (exercises.length < 2) return;
    const overview = controls.querySelector('[data-overview]');
    const focus = controls.querySelector('[data-focus]');
    const navigation = controls.querySelector('[data-focus-navigation]');
    const previous = controls.querySelector('[data-previous]');
    const next = controls.querySelector('[data-next]');
    const current = controls.querySelector('[data-current-exercise]');
    const picker = player.querySelector('.session-workout__exercise-picker');
    const notice = player.querySelector('[data-session-notice]');
    let index = 0;

    // Never hide an unsaved set, a pending camera request or a recording.
    function pending(exercise) {
        return exercise.querySelector('[data-save-state]:not([data-save-state="saved"]), [data-record-start]:disabled, [data-record-stop]:not([hidden]), [data-record-discard]:not([hidden])');
    }
    function show(target, focused) {
        if (!exercises[target]) return false;
        if (focused && exercises.some((exercise, i) => i !== target && pending(exercise))) {
            notice.textContent = player.dataset.otherChangesLabel;
            notice.scrollIntoView({block:'nearest'});
            return false;
        }
        if (notice.textContent === player.dataset.otherChangesLabel && !exercises.some(pending)) notice.textContent = '';
        index = target;
        exercises.forEach((exercise, i) => { exercise.hidden = focused && i !== index; });
        overview.setAttribute('aria-pressed', String(!focused));
        focus.setAttribute('aria-pressed', String(focused));
        navigation.hidden = !focused;
        previous.disabled = index === 0;
        next.disabled = index === exercises.length - 1;
        current.textContent = `${index + 1} / ${exercises.length} · ${exercises[index].querySelector('h2').textContent.trim()}`;
        return true;
    }
    function step(direction) {
        if (!show(index + direction, true)) return;
        if (direction > 0 && next.disabled) previous.focus();
        if (direction < 0 && previous.disabled) next.focus();
    }
    function follow(hash) {
        const target = document.getElementById(hash.slice(1));
        const position = exercises.findIndex(exercise => exercise.contains(target));
        return position < 0 || show(position, !navigation.hidden);
    }
    overview.addEventListener('click', () => show(index, false));
    focus.addEventListener('click', () => {
        const draft = exercises.findIndex(pending);
        show(draft < 0 ? index : draft, true);
    });
    previous.addEventListener('click', () => step(-1));
    next.addEventListener('click', () => step(1));
    picker?.addEventListener('click', event => {
        const link = event.target.closest('a[href^="#"]');
        if (!link) return;
        if (follow(link.hash)) picker.open = false;
        else event.preventDefault();
    });
    window.addEventListener('hashchange', () => follow(location.hash));
    follow(location.hash);
    controls.hidden = false;
})();
