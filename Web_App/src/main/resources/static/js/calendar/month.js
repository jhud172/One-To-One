(function initMonthView() {
    const view = document.querySelector('.calendar-month-view');
    if (!view || view.dataset.initialised) return;
    view.dataset.initialised = 'true';
    let hideTimer;

    let hoverTimer = null;
    let closeTimer = null;

    const preview = document.getElementById('preview-card');
    let activeItem = null;

    function positionPreviewAtItem(item) {
        if (!preview || !item) return;
        const offset = 16;
        const itemRect = item.getBoundingClientRect();
        const previewRect = preview.getBoundingClientRect();

        let left = itemRect.right + offset;
        let top = itemRect.top;

        if (left + previewRect.width > window.innerWidth - offset) {
            left = itemRect.left - previewRect.width - offset;
        }
        left = Math.max(offset, left);

        const maxTop = window.innerHeight - previewRect.height - offset;
        top = Math.min(Math.max(itemRect.top, offset), Math.max(offset, maxTop));

        preview.style.left = left + 'px';
        preview.style.top = top + 'px';
    }

    function showPreview(item) {
        clearTimeout(hideTimer);
        if (!preview) return;
        preview.classList.remove('hidden');
        preview.classList.remove('opacity-0');
        requestAnimationFrame(() => {
            positionPreviewAtItem(item);
            preview.classList.add('opacity-100');
        });
    }

    function hidePreview() {
        clearTimeout(hideTimer);
        clearTimeout(hoverTimer);
        clearTimeout(closeTimer);
        if (!preview) return;
        preview.classList.remove('opacity-100');
        preview.classList.add('opacity-0');

        hideTimer = setTimeout(() => {
            preview.classList.add('hidden');
            activeItem = null;
        }, 180);
    }

    let previewDelegated = false;
    let longPressTimer = null;
    function bindPreviewDelegation() {
        if (previewDelegated || !preview) return;
        previewDelegated = true;

        const ITEM_SELECTOR = '.calendar-item, .calendar-grouped-item';

        document.addEventListener('mouseover', (event) => {
            const item = event.target.closest(ITEM_SELECTOR);
            if (!item) return;
            if (activeItem === item) return;
            clearTimeout(closeTimer);
            clearTimeout(hoverTimer);
            activeItem = item;
            hoverTimer = setTimeout(() => {
                preview.innerHTML = buildCalendarPreviewHtml(item, preview);
                showPreview(item);
            }, 600);
        });

        document.addEventListener('mouseout', (event) => {
            const item = event.target.closest(ITEM_SELECTOR);
            if (!item) return;
            const related = event.relatedTarget;
            if (related && (related.closest?.(ITEM_SELECTOR) === item || related.closest?.('#preview-card'))) return;
            clearTimeout(hoverTimer);
            closeTimer = setTimeout(() => {
                if (!preview.matches(':hover, :focus-within')) hidePreview();
            }, 200);
        });

        // Long-press for touch devices (iPhone / Android)
        document.addEventListener('touchstart', (event) => {
            const item = event.target.closest(ITEM_SELECTOR);
            if (!item) return;
            clearTimeout(longPressTimer);
            longPressTimer = setTimeout(() => {
                activeItem = item;
                preview.innerHTML = buildCalendarPreviewHtml(item, preview);
                showPreview(item);
            }, 600);
        }, { passive: true });

        document.addEventListener('touchend', () => {
            clearTimeout(longPressTimer);
        }, { passive: true });

        document.addEventListener('touchmove', () => {
            clearTimeout(longPressTimer);
        }, { passive: true });
    }

    function attachPreviewHandlers() {
        bindPreviewDelegation();
    }

    document.addEventListener('keydown', event => {
        if (!preview) return;
        if (event.key === 'Escape' && !preview.classList.contains('hidden')) {
            if (preview.contains(document.activeElement)) activeItem?.focus({ preventScroll: true });
            hidePreview();
        } else if (event.key === 'Enter' || event.key === ' ') {
            const item = event.target.closest('[aria-controls="preview-card"]');
            if (!item) return;
            event.preventDefault();
            item.click();
            (preview.querySelector('button') || preview).focus({ preventScroll: true });
        }
    });
    document.addEventListener('pointerdown', event => {
        if (preview && activeItem && !preview.contains(event.target) && !activeItem.contains(event.target)) hidePreview();
    });

    function attachDayCardNavigation(root) {
        if (!root) return;

        root.querySelectorAll('.calendar-day-card[data-day-link]').forEach((card) => {
            if (card.dataset.dayCardNavBound === 'true') return;
            card.dataset.dayCardNavBound = 'true';
            card.classList.add('cursor-pointer');

            card.addEventListener('click', (event) => {
                if (event.defaultPrevented) return;
                if (event.target.closest('a, button, input, textarea, select, form')) return;
                const item = event.target.closest('.calendar-item, .calendar-grouped-item');
                if (item && preview) {
                    clearTimeout(hoverTimer);
                    clearTimeout(closeTimer);
                    activeItem = item;
                    preview.innerHTML = buildCalendarPreviewHtml(item, preview);
                    showPreview(item);
                    return;
                }

                const href = card.getAttribute('data-day-link');
                if (href) {
                    window.location.href = href;
                }
            });
        });
    }

    if (preview) {
        preview.addEventListener('mouseenter', () => clearTimeout(closeTimer));
        preview.addEventListener('mouseleave', () => {
            closeTimer = setTimeout(() => hidePreview(), 250);
        });
    }

    function handlePreviewAction(actionEl, event) {
        if (!actionEl || !activeItem) return;
        event.preventDefault();
        event.stopPropagation();
        const action = actionEl.getAttribute('data-preview-action');
        if (action === 'complete') {
            const item = activeItem;
            completeCalendarTask(item, actionEl).then(confirmed => {
                if (confirmed && activeItem === item) {
                    preview.innerHTML = buildCalendarPreviewHtml(item, preview);
                    preview.querySelector('a')?.focus({preventScroll: true});
                }
            });
        }
        if (action === 'workout-log') {
            const occId = activeItem.dataset.id;
            window.location.href = occId ? `/workout-session/launch/occurrence/${occId}` : '/workout-management';
        }
        if (action === 'workout-review') {
            const occId = activeItem.dataset.id;
            window.location.href = occId ? `/workout-session/launch/occurrence/${occId}` : '/workout-management';
        }
    }

    preview?.addEventListener('click', (event) => {
        const actionEl = event.target.closest('[data-preview-action]');
        if (!actionEl) return;
        handlePreviewAction(actionEl, event);
    });

    document.addEventListener('click', (event) => {
        const actionEl = event.target.closest('[data-preview-action]');
        if (!actionEl) return;
        handlePreviewAction(actionEl, event);
    }, true);

    window.addEventListener('resize', () => {
        if (!preview || preview.classList.contains('hidden') || !activeItem) return;
        positionPreviewAtItem(activeItem);
    });

    let monthPane = document.querySelector('[data-month-pane]');
    const paneYear = parseInt(monthPane?.getAttribute('data-pane-year') || '', 10);
    const paneMonth = parseInt(monthPane?.getAttribute('data-pane-month') || '', 10);
    let currentYear = Number.isFinite(paneYear) ? paneYear : new Date().getFullYear();
    let currentMonth = Number.isFinite(paneMonth) ? paneMonth : new Date().getMonth() + 1;
    const heatmapCache = new WeakMap();

    const monthNameEl = document.getElementById('month-name');
    const monthYearEl = document.getElementById('month-year');
    const monthRedirectInput = document.getElementById('month-redirect');
    const jumpTodayBtn = document.getElementById('month-jump-today');
    const jumpDateInput = document.getElementById('month-jump-date');
    const jumpDateBtn = document.getElementById('month-jump-date-go');
    const jumpNextWorkoutBtn = document.getElementById('month-jump-next-workout');
    const jumpTaskInput = document.getElementById('month-jump-task');
    const jumpTaskBtn = document.getElementById('month-jump-task-go');
    const jumpStatusEl = document.getElementById('month-jump-status');
    const jumpControls = [jumpTodayBtn, jumpDateInput, jumpDateBtn, jumpNextWorkoutBtn, jumpTaskInput, jumpTaskBtn].filter(Boolean);
    let jumpActionInProgress = false;

    function setMonthHeader(year, month) {
        if (monthNameEl) {
            monthNameEl.textContent = new Date(year, month - 1, 1).toLocaleString(document.documentElement.lang || 'en-GB', { month: 'long' });
        }
        if (monthYearEl) {
            monthYearEl.textContent = String(year);
        }
        if (monthRedirectInput) {
            monthRedirectInput.value = `/calendar?view=month&month=${month}&year=${year}`;
        }
    }

    function formatDate(year, month, day) {
        const mm = String(month).padStart(2, '0');
        const dd = String(day).padStart(2, '0');
        return `${year}-${mm}-${dd}`;
    }

    function heatClassFor(loadScore) {
        if (loadScore <= 0) return 'heat-none';
        if (loadScore <= 3) return 'heat-low';
        if (loadScore <= 7) return 'heat-med';
        return 'heat-high';
    }

    function normaliseSummaries(summaries) {
        if (Array.isArray(summaries)) return summaries;
        if (Array.isArray(summaries?.items)) return summaries.items;
        if (Array.isArray(summaries?.summaries)) return summaries.summaries;
        return [];
    }

    function applySummaryToPane(pane, summaries) {
        if (!pane) return;
        const summaryMap = new Map(normaliseSummaries(summaries).map((item) => [item.date, item]));

        pane.querySelectorAll('.calendar-day-card[data-date]').forEach((card) => {
            const date = card.getAttribute('data-date');
            const summary = summaryMap.get(date);
            const loadScore = summary ? summary.loadScore : 0;
            card.setAttribute('data-load', String(loadScore));
            card.classList.remove('heat-none', 'heat-low', 'heat-med', 'heat-high');
            card.classList.add(heatClassFor(loadScore));

            const workoutIcon = card.querySelector('.calendar-icon-workout');
            const nutritionIcon = card.querySelector('.calendar-icon-nutrition');
            const prIcon = card.querySelector('.calendar-icon-pr');
            const prCount = card.querySelector('[data-pr-count]');

            if (workoutIcon) workoutIcon.classList.toggle('hidden', !(summary && summary.hasWorkout));
            if (nutritionIcon) nutritionIcon.classList.toggle('hidden', !(summary && summary.hasNutrition));

            if (prIcon) {
                const count = summary ? summary.prHitCount : 0;
                prIcon.classList.toggle('hidden', count <= 0);
                if (prCount) {
                    prCount.textContent = count > 1 ? String(count) : '';
                    prCount.classList.toggle('hidden', count <= 1);
                }
            }
        });
    }

    async function fetchHeatmapSummary(pane, start, end) {
        if (heatmapCache.has(pane)) return heatmapCache.get(pane);

        const url = new URL('/api/calendar/summary', window.location.origin);
        url.searchParams.set('start', start);
        url.searchParams.set('end', end);
        const res = await fetch(url, { credentials: 'same-origin' });
        if (!res.ok) throw new Error(`Failed to load calendar summary: ${res.status}`);
        const data = await res.json();
        heatmapCache.set(pane, data);
        return data;
    }

    async function updateHeatmapForPane(pane) {
        if (!pane) return;
        const year = parseInt(pane.getAttribute('data-pane-year') || '', 10);
        const month = parseInt(pane.getAttribute('data-pane-month') || '', 10);
        if (!Number.isFinite(year) || !Number.isFinite(month)) return;

        const lastDay = new Date(year, month, 0).getDate();
        const start = formatDate(year, month, 1);
        const end = formatDate(year, month, lastDay);
        try {
            const summary = await fetchHeatmapSummary(pane, start, end);
            applySummaryToPane(pane, summary);
        } catch (err) {
            console.error(err);
        }
    }

    function setJumpStatus(message, type = 'error') {
        if (!jumpStatusEl) return;
        jumpStatusEl.textContent = message || '';
        jumpStatusEl.classList.toggle('is-visible', !!message);
        jumpStatusEl.classList.toggle('is-error', !!message && type === 'error');
        jumpStatusEl.classList.toggle('is-success', !!message && type === 'success');
    }

    function setJumpControlsDisabled(disabled) {
        jumpControls.forEach((control) => {
            control.disabled = disabled;
        });
    }

    async function runJumpAction(action) {
        if (jumpActionInProgress) return;
        const focusedControl = jumpControls.includes(document.activeElement)
            ? document.activeElement
            : null;
        jumpActionInProgress = true;
        setJumpControlsDisabled(true);
        try {
            await action();
        } catch (error) {
            console.error(error);
            setJumpStatus('Jump failed. Please try again.', 'error');
        } finally {
            setJumpControlsDisabled(false);
            jumpActionInProgress = false;
            if (focusedControl?.isConnected) {
                focusedControl.focus();
            }
        }
    }

    function toLocalIsoDate(date) {
        const yyyy = date.getFullYear();
        const mm = String(date.getMonth() + 1).padStart(2, '0');
        const dd = String(date.getDate()).padStart(2, '0');
        return `${yyyy}-${mm}-${dd}`;
    }

    function parseIsoDateInput(value) {
        if (!value || !/^\d{4}-\d{2}-\d{2}$/.test(value)) return null;
        const [year, month, day] = value.split('-').map((part) => parseInt(part, 10));
        if (!Number.isFinite(year) || !Number.isFinite(month) || !Number.isFinite(day)) return null;
        return new Date(year, month - 1, day);
    }

    function getCurrentPane() {
        return monthPane;
    }

    function clearJumpHighlights() {
        document.querySelectorAll('.calendar-day-card--jump-target').forEach((card) => {
            card.classList.remove('calendar-day-card--jump-target');
        });
    }

    function scrollJumpTargetIntoView(card) {
        if (!card) return;
        const rect = card.getBoundingClientRect();
        const topInset = 110;
        const bottomInset = 24;
        const outsideViewport = rect.top < topInset || rect.bottom > (window.innerHeight - bottomInset);
        if (!outsideViewport) return;
        card.scrollIntoView({ behavior: 'smooth', block: 'center', inline: 'nearest' });
    }

    function highlightJumpCard(card) {
        if (!card) return false;
        clearJumpHighlights();
        card.classList.add('calendar-day-card--jump-target');
        scrollJumpTargetIntoView(card);
        setTimeout(() => {
            card.classList.remove('calendar-day-card--jump-target');
        }, 1800);
        return true;
    }

    function findDateCardInCurrentPane(dateIso) {
        const pane = getCurrentPane();
        if (!pane) return null;
        return pane.querySelector(`.calendar-day-card[data-date="${dateIso}"]`);
    }

    function sortedCardsInPane(pane) {
        return Array.from(pane.querySelectorAll('.calendar-day-card[data-date]')).sort((a, b) => {
            return (a.dataset.date || '').localeCompare(b.dataset.date || '');
        });
    }

    function findNextWorkoutCard(pane, fromDateIso) {
        const cards = sortedCardsInPane(pane);
        return cards.find((card) => {
            const date = card.dataset.date || '';
            if (date < fromDateIso) return false;
            return !!card.querySelector('.calendar-item[data-type="occurrence"]');
        }) || null;
    }

    function findTaskCardByQuery(pane, query, fromDateIso) {
        const cards = sortedCardsInPane(pane);
        return cards.find((card) => {
            const date = card.dataset.date || '';
            if (date < fromDateIso) return false;
            return Array.from(card.querySelectorAll('.calendar-item[data-type="task"]')).some((item) => {
                const title = (item.dataset.title || '').toLowerCase();
                return title.includes(query);
            });
        }) || null;
    }

    async function jumpToDate(dateIso, successMessage = 'Jumped to selected date.') {
        const parsed = parseIsoDateInput(dateIso);
        if (!parsed) {
            setJumpStatus('Please enter a valid date.', 'error');
            return;
        }
        const targetYear = parsed.getFullYear();
        const targetMonth = parsed.getMonth() + 1;
        if (targetYear !== currentYear || targetMonth !== currentMonth) {
            if (!await showMonth(targetYear * 12 + targetMonth - 1)) return;
        }
        const targetCard = findDateCardInCurrentPane(dateIso);
        if (!highlightJumpCard(targetCard)) {
            setJumpStatus('No day card found for that date.', 'error');
            return;
        }
        setJumpStatus(successMessage, 'success');
    }

    async function jumpToNextWorkout() {
        const pane = getCurrentPane();
        if (!pane) return;
        const fromDateIso = toLocalIsoDate(new Date());
        const targetCard = findNextWorkoutCard(pane, fromDateIso);
        if (!targetCard) {
            setJumpStatus('No upcoming workout found in this month.', 'error');
            return;
        }
        highlightJumpCard(targetCard);
        setJumpStatus('Jumped to next workout.', 'success');
    }

    async function jumpToTask() {
        const query = (jumpTaskInput?.value || '').trim().toLowerCase();
        if (!query) {
            setJumpStatus('Please enter a task name to search.', 'error');
            return;
        }
        const pane = getCurrentPane();
        if (!pane) return;
        const fromDateIso = toLocalIsoDate(new Date());
        const targetCard = findTaskCardByQuery(pane, query, fromDateIso);
        if (!targetCard) {
            setJumpStatus('No matching task found in this month.', 'error');
            return;
        }
        highlightJumpCard(targetCard);
        setJumpStatus('Jumped to matching task.', 'success');
    }

    jumpTodayBtn?.addEventListener('click', () => {
        runJumpAction(() => jumpToDate(toLocalIsoDate(new Date()), 'Jumped to today.'));
    });

    jumpDateBtn?.addEventListener('click', () => {
        runJumpAction(() => jumpToDate(jumpDateInput?.value || ''));
    });

    jumpDateInput?.addEventListener('keydown', (event) => {
        if (event.key !== 'Enter') return;
        event.preventDefault();
        runJumpAction(() => jumpToDate(jumpDateInput.value || ''));
    });

    jumpNextWorkoutBtn?.addEventListener('click', () => {
        runJumpAction(() => jumpToNextWorkout());
    });

    jumpTaskBtn?.addEventListener('click', () => {
        runJumpAction(() => jumpToTask());
    });

    jumpTaskInput?.addEventListener('keydown', (event) => {
        if (event.key !== 'Enter') return;
        event.preventDefault();
        runJumpAction(() => jumpToTask());
    });

    jumpDateInput?.addEventListener('input', () => {
        if (jumpStatusEl?.classList.contains('is-error')) {
            setJumpStatus('', 'error');
        }
    });

    jumpTaskInput?.addEventListener('input', () => {
        if (jumpStatusEl?.classList.contains('is-error')) {
            setJumpStatus('', 'error');
        }
    });

    const carousel = document.getElementById('month-carousel');
    const track = document.getElementById('month-carousel-track');
    const expandToggle = document.getElementById('month-expand-toggle');
    const monthPrevBtn = document.getElementById('month-prev');
    const monthNextBtn = document.getElementById('month-next');
    // Hold five real panes. A hidden pane is detached, so schedule previews,
    // shortcuts and assistive technology always operate on just the visible days.
    const selectedIndex = () => currentYear * 12 + currentMonth - 1;
    const yearOf = index => Math.floor(index / 12);
    const monthOf = index => index % 12 + 1;
    const paneCache = new Map([[selectedIndex(), { pane: monthPane }]]);
    const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)');
    let wanted = selectedIndex();
    let expanded = false;
    let requestId = 0;

    function monthUrl(index) {
        return `/calendar?view=month&month=${monthOf(index)}&year=${yearOf(index)}`;
    }

    async function loadPane(index) {
        const cached = paneCache.get(index);
        if (cached) return cached.pane || cached.pending;
        const year = yearOf(index);
        const month = monthOf(index);
        const entry = { controller: new AbortController() };
        paneCache.set(index, entry);
        entry.pending = (async () => {
            try {
                const response = await fetch(`/calendar/month-fragment?year=${year}&month=${month}`, {
                    headers: { 'X-Requested-With': 'XMLHttpRequest' },
                    credentials: 'same-origin',
                    signal: entry.controller.signal
                });
                if (!response.ok || response.redirected) throw new Error('Month unavailable');
                const doc = new DOMParser().parseFromString(await response.text(), 'text/html');
                const pane = doc.querySelector('[data-month-pane]');
                if (Number(pane?.dataset.paneYear) !== year || Number(pane?.dataset.paneMonth) !== month
                    || !pane.querySelector('.calendar-day-card[data-date]')) {
                    throw new Error('Unexpected calendar month');
                }
                attachDayCardNavigation(pane);
                entry.pane = pane;
                return pane;
            } catch (error) {
                if (paneCache.get(index) === entry) paneCache.delete(index);
                throw error;
            }
        })();
        return entry.pending;
    }

    function discardDistantMonths() {
        for (const [index, entry] of paneCache) {
            if (Math.abs(index - selectedIndex()) <= 2 || index === wanted) continue;
            entry.controller?.abort();
            paneCache.delete(index);
        }
    }

    function renderNeighbour(button, index, pane) {
        if (!expanded || Math.abs(index - selectedIndex()) !== 1) return;
        const label = new Date(yearOf(index), monthOf(index) - 1, 1)
            .toLocaleDateString(document.documentElement.lang || 'en-GB', { year: 'numeric', month: 'long' });
        button.textContent = label;
        if (!pane) return;
        const miniature = document.createElement('span');
        miniature.className = 'calendar-mini-grid';
        miniature.setAttribute('aria-hidden', 'true');
        for (const day of pane.querySelectorAll('.calendar-month-grid > .calendar-day-card')) {
            const cell = document.createElement('span');
            cell.dataset.status = day.dataset.progress || day.dataset.status || '';
            cell.textContent = day.dataset.date ? Number(day.dataset.date.slice(-2)) : '';
            miniature.append(cell);
        }
        button.append(miniature);
    }

    function prepareNeighbours() {
        discardDistantMonths();
        for (const offset of [-1, 1, -2, 2]) {
            const index = selectedIndex() + offset;
            const button = Math.abs(offset) === 1 && expanded
                ? carousel.querySelector(`[data-offset="${offset}"]`) : null;
            if (button) renderNeighbour(button, index, paneCache.get(index)?.pane);
            loadPane(index).then(pane => {
                if (button && selectedIndex() + offset === index) renderNeighbour(button, index, pane);
            }).catch(() => {
                // A failed speculative request is retried on demand. The month
                // remains visible and its buttons still work on a slow network.
            });
        }
    }

    async function showMonth(index, push = true) {
        const id = ++requestId;
        const feedback = document.getElementById('month-load-feedback');
        feedback.hidden = true;
        wanted = index;
        discardDistantMonths();
        const previous = selectedIndex();
        if (index === previous) {
            carousel.removeAttribute('aria-busy');
            return true;
        }
        carousel.setAttribute('aria-busy', 'true');
        let pane;
        try {
            pane = await loadPane(index);
        } catch {
            if (id === requestId) {
                wanted = previous;
                carousel.removeAttribute('aria-busy');
                if (!push) history.replaceState(history.state, '', monthUrl(previous));
                feedback.hidden = false;
                feedback.textContent = carousel.dataset.unavailable;
            }
            return false;
        }
        if (id !== requestId) return false;
        clearTimeout(hoverTimer);
        clearTimeout(longPressTimer);
        hidePreview();
        setJumpStatus('');
        const restoreFocus = monthPane.contains(document.activeElement);
        monthPane.removeAttribute('data-pane-center');
        monthPane = pane;
        monthPane.dataset.paneCenter = 'true';
        currentYear = yearOf(index);
        currentMonth = monthOf(index);
        track.replaceChildren(monthPane);
        if (restoreFocus) carousel.focus({ preventScroll: true });
        setMonthHeader(currentYear, currentMonth);
        monthPrevBtn.href = monthUrl(index - 1);
        monthNextBtn.href = monthUrl(index + 1);
        if (push) history.pushState(null, '', monthUrl(index));
        if (!reducedMotion.matches) {
            const inset = (index - previous > 0 ? 1 : -1) * (getComputedStyle(carousel).direction === 'rtl' ? -1 : 1);
            track.animate([{ transform: `translateX(${inset * 8}%)` }, { transform: 'none' }],
                { duration: 220, easing: 'ease-out' });
        }
        carousel.removeAttribute('aria-busy');
        updateHeatmapForPane(monthPane);
        prepareNeighbours();
        document.dispatchEvent(new Event('calendar:month-changed'));
        return true;
    }

    if (carousel && track && monthPane) {
        const initialIndex = selectedIndex();
        monthPane.dataset.paneCenter = 'true';
        const expandLabel = expandToggle?.textContent;
        expandToggle?.addEventListener('click', () => {
            expanded = !expanded;
            carousel.classList.toggle('is-expanded', expanded);
            expandToggle.classList.toggle('active', expanded);
            expandToggle.setAttribute('aria-pressed', String(expanded));
            expandToggle.textContent = expanded ? expandToggle.dataset.collapse : expandLabel;
            if (expanded) prepareNeighbours();
        });
        carousel.querySelectorAll('[data-offset]').forEach(button => {
            button.addEventListener('click', () => showMonth(wanted + Number(button.dataset.offset)));
        });
        for (const [button, offset] of [[monthPrevBtn, -1], [monthNextBtn, 1]]) {
            button.addEventListener('click', event => {
                if (event.ctrlKey || event.shiftKey || event.altKey || event.metaKey || event.button !== 0) return;
                event.preventDefault();
                showMonth(wanted + offset);
            });
        }
        window.addEventListener('popstate', () => {
            const params = new URLSearchParams(location.search);
            const year = Number(params.get('year'));
            const month = Number(params.get('month'));
            showMonth(year && month ? year * 12 + month - 1 : initialIndex, false);
        });

        // Only capture a horizontal drag. A tap must reach the original card,
        // and vertical gestures must still scroll the task list or page.
        const readingDirection = getComputedStyle(carousel).direction === 'rtl' ? -1 : 1;
        let drag = null;
        let suppressClick = false;
        carousel.addEventListener('pointerdown', event => {
            suppressClick = false;
            if (event.isPrimary && event.button === 0) {
                drag = { id: event.pointerId, x: event.clientX, y: event.clientY };
            }
        });
        carousel.addEventListener('pointermove', event => {
            if (drag?.id !== event.pointerId || drag.horizontal) return;
            const x = Math.abs(event.clientX - drag.x);
            const y = Math.abs(event.clientY - drag.y);
            if (Math.max(x, y) < 10) return;
            if (x <= y) {
                drag = null;
                return;
            }
            drag.horizontal = true;
            clearTimeout(longPressTimer);
            carousel.setPointerCapture(event.pointerId);
            carousel.classList.add('is-dragging');
        });
        carousel.addEventListener('pointerup', event => {
            if (drag?.id !== event.pointerId) return;
            const delta = drag.x - event.clientX;
            suppressClick = Boolean(drag.horizontal);
            if (suppressClick && Math.abs(delta) > 46) showMonth(wanted + Math.sign(delta) * readingDirection);
            drag = null;
            carousel.classList.remove('is-dragging');
        });
        carousel.addEventListener('pointercancel', () => {
            carousel.classList.remove('is-dragging');
            drag = null;
        });
        carousel.addEventListener('click', event => {
            if (!suppressClick || event.detail === 0) return;
            event.preventDefault();
            event.stopPropagation();
        }, true);
        carousel.addEventListener('keydown', event => {
            if (event.target !== carousel || !['ArrowLeft', 'ArrowRight'].includes(event.key)) return;
            event.preventDefault();
            showMonth(wanted + (event.key === 'ArrowRight' ? 1 : -1) * readingDirection);
        });
        let wheelDistance = 0;
        let lastWheel = 0;
        carousel.addEventListener('wheel', event => {
            if (!expanded || event.ctrlKey || Math.abs(event.deltaX) <= Math.abs(event.deltaY)) return;
            event.preventDefault();
            if (event.timeStamp - lastWheel > 160 || Math.sign(event.deltaX) !== Math.sign(wheelDistance)) {
                wheelDistance = 0;
            }
            lastWheel = event.timeStamp;
            const previousDistance = Math.abs(wheelDistance);
            wheelDistance += event.deltaX;
            if (previousDistance < 60 && Math.abs(wheelDistance) >= 60) {
                showMonth(wanted + Math.sign(wheelDistance) * readingDirection);
            }
        }, { passive: false });
        prepareNeighbours();
    }

    attachPreviewHandlers(document);
    attachDayCardNavigation(document);
    setMonthHeader(currentYear, currentMonth);
    updateHeatmapForPane(monthPane);

    // Motivation Mode toggle - shows activity type stickers on calendar day cells
    (function initMotivationMode() {
        const btn = document.getElementById('motivation-mode-toggle');
        if (!btn) return;
        let active = false;

        function applyMotivationMode(on) {
            document.querySelectorAll('.activity-sticker-row').forEach(row => {
                if (on) {
                    row.classList.remove('hidden');
                } else {
                    row.classList.add('hidden');
                }
            });
            document.querySelectorAll('.calendar-day-content').forEach(cell => {
                if (on) {
                    cell.classList.add('motivation-mode');
                } else {
                    cell.classList.remove('motivation-mode');
                }
            });
            btn.setAttribute('aria-pressed', on ? 'true' : 'false');
            btn.classList.toggle('calendar-action-btn--active', on);
        }

        btn.addEventListener('click', () => {
            active = !active;
            applyMotivationMode(active);
        });
    }());

    const urlParams = new URLSearchParams(window.location.search);
    const jumpDateFromUrl = urlParams.get('jumpDate');
    if (jumpDateFromUrl) {
        runJumpAction(() => jumpToDate(jumpDateFromUrl));
    }

    // ===== STICKER CALENDAR =====
    (function initStickerCalendar() {
        const planningPanel = document.getElementById('planning-view-panel');
        const stickerPanel = document.getElementById('sticker-view-panel');
        const btnPlanning = document.getElementById('btn-planning-mode');
        const btnMotivation = document.getElementById('btn-motivation-mode');
        const stickerGrid = document.getElementById('sticker-month-grid');
        const targetFill = document.getElementById('sticker-target-fill');
        const targetCount = document.getElementById('sticker-target-count');
        const tooltip = document.getElementById('sticker-tooltip');
        const insightsEl = document.getElementById('motivation-insights');
        let activeTooltipBadge = null;

        if (!planningPanel || !stickerPanel || !stickerGrid) return;

        let currentPack = 'STARS';
        let isStickerMode = false;

        // ---- Pack icons ----
        const PACKS = {
            STARS: {
                legs:    '\uD83C\uDF1F',
                push:    '\u2B50',
                pull:    '\uD83D\uDCAB',
                cardio:  '\u2728',
                core:    '\uD83C\uDF20',
                default: '\u2B50'
            },
            SPORT: {
                legs:    '\uD83E\uDDB5',
                push:    '\uD83D\uDCAA',
                pull:    '\uD83C\uDFCB\uFE0F',
                cardio:  '\uD83C\uDFC3',
                core:    '\uD83E\uDDD8',
                default: '\uD83C\uDFCB\uFE0F'
            },
            EMOJI: {
                legs:    '\uD83D\uDD25',
                push:    '\uD83D\uDCA5',
                pull:    '\uD83C\uDFAF',
                cardio:  '\u26A1',
                core:    '\uD83C\uDF96\uFE0F',
                default: '\uD83C\uDF89'
            }
        };

        const TYPE_CLASSES = {
            legs:    'sticker-badge--legs',
            push:    'sticker-badge--push',
            pull:    'sticker-badge--pull',
            cardio:  'sticker-badge--cardio',
            core:    'sticker-badge--core',
            default: 'sticker-badge--default'
        };

        function detectWorkoutType(name) {
            if (!name) return 'default';
            const n = name.toLowerCase();
            if (n.includes('leg') || n.includes('squat') || n.includes('lower')) return 'legs';
            if (n.includes('push') || n.includes('chest') || n.includes('shoulder') || n.includes('press')) return 'push';
            if (n.includes('pull') || n.includes('back') || n.includes('row') || n.includes('deadlift')) return 'pull';
            if (n.includes('run') || n.includes('cardio') || n.includes('cycle') || n.includes('swim')) return 'cardio';
            if (n.includes('core') || n.includes('abs') || n.includes('plank')) return 'core';
            return 'default';
        }

        // ---- Read pane data ----
        function readPaneData() {
            const pane = monthPane || document.querySelector('[data-pane-center="true"]') || document.querySelector('[data-month-pane]');
            const source = pane?.querySelector('[data-sticker-session-source]');
            if (!source) return null;

            const sessions = {};
            source.querySelectorAll('[data-sticker-session-day]').forEach((dayEl) => {
                const date = dayEl.getAttribute('data-date');
                if (!date) return;
                sessions[date] = Array.from(dayEl.querySelectorAll('[data-sticker-session-name]'))
                    .map((nameEl) => nameEl.textContent.trim())
                    .filter(Boolean);
            });

            return {
                sessions,
                pack: source.getAttribute('data-sticker-pack') || 'STARS',
                target: parseInt(source.getAttribute('data-sticker-target') || '12', 10),
                completed: parseInt(source.getAttribute('data-sticker-completed') || '0', 10),
                year: parseInt(source.getAttribute('data-sticker-year') || '0', 10),
                month: parseInt(source.getAttribute('data-sticker-month') || '0', 10)
            };
        }

        // ---- Build sticker grid ----
        function buildStickerGrid() {
            const data = readPaneData();
            if (!data) { stickerGrid.innerHTML = ''; if (insightsEl) insightsEl.innerHTML = ''; return; }

            const sessions = data.sessions || {};
            const target = data.target || 12;
            const completed = data.completed || 0;
            const year = data.year;
            const month = data.month;
            const pack = currentPack;
            const icons = PACKS[pack] || PACKS.STARS;

            // Update target bar
            const pct = target > 0 ? Math.min(100, Math.round((completed / target) * 100)) : 0;
            if (targetFill) {
                targetFill.style.width = pct + '%';
                targetFill.className = 'sticker-target-progress-fill' +
                    (pct >= 100 ? ' met' : pct >= 70 ? ' near' : '');
                const progressWrap = targetFill.parentElement;
                if (progressWrap) progressWrap.setAttribute('aria-valuenow', pct);
            }
            if (targetCount) {
                targetCount.textContent = completed + ' / ' + target;
            }

            // ---- Build motivation insights ----
            if (insightsEl && year && month) {
                const activeDays = Object.keys(sessions).filter(d => sessions[d] && sessions[d].length > 0).length;

                // Compute current streak (consecutive days with sessions ending at or before today)
                // month is 1-indexed; new Date(year, month, 0) gives last day of month (day-0 trick)
                const now = new Date();
                const todayIso = now.getFullYear() + '-' + String(now.getMonth() + 1).padStart(2, '0') + '-' + String(now.getDate()).padStart(2, '0');
                let streak = 0;
                const lastDayOfMonth = new Date(year, month, 0);
                const checkDate = new Date(Math.min(now.getTime(), lastDayOfMonth.getTime()));
                for (let i = 0; i < 31; i++) {
                    const ds = checkDate.getFullYear() + '-' + String(checkDate.getMonth() + 1).padStart(2, '0') + '-' + String(checkDate.getDate()).padStart(2, '0');
                    if (ds > todayIso) { checkDate.setDate(checkDate.getDate() - 1); continue; }
                    if (sessions[ds] && sessions[ds].length > 0) {
                        streak++;
                        checkDate.setDate(checkDate.getDate() - 1);
                    } else {
                        break;
                    }
                }

                // Pick motivational message
                const MESSAGES = [
                    { min: 100, msg: '\uD83C\uDFC6 Goal smashed! You\'re unstoppable this month!', cls: 'motivation-insights__msg--gold' },
                    { min: 70,  msg: '\uD83D\uDD25 Almost there - keep the fire burning!', cls: 'motivation-insights__msg--amber' },
                    { min: 40,  msg: '\uD83D\uDCAA Good progress - stay consistent!', cls: '' },
                    { min: 1,   msg: '\uD83D\uDE80 You\'ve started - now build the habit!', cls: '' },
                    { min: 0,   msg: '\u2728 Log your first workout to start your journey!', cls: '' }
                ];
                const msgEntry = MESSAGES.find(m => pct >= m.min) || MESSAGES[MESSAGES.length - 1];

                insightsEl.innerHTML =
                    '<div class="motivation-insights__stats">' +
                        '<div class="motivation-insights__stat">' +
                            '<span class="motivation-insights__stat-value">' + activeDays + '</span>' +
                            '<span class="motivation-insights__stat-label">Active days</span>' +
                        '</div>' +
                        '<div class="motivation-insights__stat">' +
                            '<span class="motivation-insights__stat-value">' + completed + '</span>' +
                            '<span class="motivation-insights__stat-label">Workouts</span>' +
                        '</div>' +
                        (streak > 0 ? '<div class="motivation-insights__stat">' +
                            '<span class="motivation-insights__stat-value motivation-insights__stat-value--streak">\uD83D\uDD25 ' + streak + '</span>' +
                            '<span class="motivation-insights__stat-label">Day streak</span>' +
                        '</div>' : '') +
                        '<div class="motivation-insights__stat">' +
                            '<span class="motivation-insights__stat-value">' + pct + '%</span>' +
                            '<span class="motivation-insights__stat-label">Goal complete</span>' +
                        '</div>' +
                    '</div>' +
                    '<p class="motivation-insights__msg ' + msgEntry.cls + '">' + msgEntry.msg + '</p>';
            }

            if (!year || !month) { stickerGrid.innerHTML = ''; return; }

            // Build calendar cells
            const firstDay = new Date(year, month - 1, 1);
            // ISO week starts Monday (1=Mon,...,7=Sun)
            let startDow = firstDay.getDay(); // 0=Sun
            startDow = startDow === 0 ? 6 : startDow - 1; // convert to 0=Mon
            const daysInMonth = new Date(year, month, 0).getDate();
            const today = new Date();
            const todayStr = today.getFullYear() + '-' +
                String(today.getMonth() + 1).padStart(2, '0') + '-' +
                String(today.getDate()).padStart(2, '0');

            let html = '';
            // Leading placeholders
            for (let i = 0; i < startDow; i++) {
                html += '<div class="sticker-placeholder"></div>';
            }
            for (let d = 1; d <= daysInMonth; d++) {
                const isoDate = year + '-' + String(month).padStart(2, '0') + '-' + String(d).padStart(2, '0');
                const isToday = isoDate === todayStr;
                const daySessions = sessions[isoDate] || [];
                html += '<div class="sticker-day-cell' + (isToday ? ' sticker-today' : '') + '" data-date="' + isoDate + '">';
                html += '<span class="sticker-day-number">' + d + '</span>';
                if (daySessions.length > 0) {
                    const MAX_VISIBLE = 3;
                    const visible = daySessions.slice(0, MAX_VISIBLE);
                    visible.forEach(function(name) {
                        const type = detectWorkoutType(name);
                        const icon = icons[type] || icons.default;
                        const cls = TYPE_CLASSES[type] || TYPE_CLASSES.default;
                        const safeTitle = window.OneToOneDom.escapeHtml(name);
                        html += '<button type="button" class="sticker-badge ' + cls + '" ' +
                            'tabindex="0" ' +
                            'aria-label="Completed workout: ' + safeTitle + '" ' +
                            'data-sticker-name="' + safeTitle + '" ' +
                            'data-sticker-date="' + isoDate + '">' +
                            icon + '</button>';
                    });
                    if (daySessions.length > MAX_VISIBLE) {
                        const extra = daySessions.length - MAX_VISIBLE;
                        html += '<span class="sticker-badge sticker-badge--extra" aria-label="+' + extra + ' more workouts">+' + extra + '</span>';
                    }
                }
                html += '</div>';
            }
            stickerGrid.innerHTML = html;
        }

        // ---- Tooltip logic ----
        function showTooltip(badge) {
            if (!tooltip) return;
            if (activeTooltipBadge && activeTooltipBadge !== badge) {
                activeTooltipBadge.removeAttribute('aria-describedby');
            }
            activeTooltipBadge = badge;
            badge.setAttribute('aria-describedby', 'sticker-tooltip');
            const name = window.OneToOneDom.escapeHtml(badge.dataset.stickerName || 'Workout');
            const date = badge.dataset.stickerDate || '';
            const formattedDate = date ? new Date(date + 'T00:00:00').toLocaleDateString('en-GB', { day: 'numeric', month: 'long', year: 'numeric' }) : '';
            tooltip.innerHTML =
                '<div class="sticker-tooltip-title">\u2713 ' + name + '</div>' +
                (formattedDate ? '<div class="sticker-tooltip-meta">' + formattedDate + '</div>' : '') +
                '<div class="sticker-tooltip-meta" style="margin-top:0.25rem">Workout completed \uD83D\uDCAA</div>';

            tooltip.hidden = false;
            tooltip.setAttribute('aria-hidden', 'false');
            const rect = badge.getBoundingClientRect();
            const tw = 220;
            let left = rect.right + 10;
            if (left + tw > window.innerWidth - 8) left = rect.left - tw - 10;
            left = Math.max(8, left);
            let top = rect.top;
            const th2 = tooltip.offsetHeight || 80;
            if (top + th2 > window.innerHeight - 8) top = window.innerHeight - th2 - 8;
            top = Math.max(8, top);

            tooltip.style.left = left + 'px';
            tooltip.style.top = top + 'px';
            tooltip.classList.add('visible');
        }

        function hideTooltip() {
            activeTooltipBadge?.removeAttribute('aria-describedby');
            activeTooltipBadge = null;
            if (tooltip) {
                tooltip.classList.remove('visible');
                tooltip.setAttribute('aria-hidden', 'true');
                tooltip.hidden = true;
            }
        }

        // ---- Event delegation for sticker grid ----
        stickerGrid.addEventListener('mouseover', function(e) {
            const badge = e.target.closest('.sticker-badge[data-sticker-name]');
            if (badge) showTooltip(badge);
        });
        stickerGrid.addEventListener('mouseout', function(e) {
            if (!e.target.closest('.sticker-badge[data-sticker-name]')) return;
            hideTooltip();
        });
        stickerGrid.addEventListener('focusin', function(e) {
            const badge = e.target.closest('.sticker-badge[data-sticker-name]');
            if (badge) showTooltip(badge);
        });
        stickerGrid.addEventListener('focusout', function(e) {
            if (e.target.closest('.sticker-badge[data-sticker-name]')) hideTooltip();
        });
        // Touch/tap for mobile
        stickerGrid.addEventListener('click', function(e) {
            const badge = e.target.closest('.sticker-badge[data-sticker-name]');
            if (!badge) { hideTooltip(); return; }
            if (tooltip && tooltip.classList.contains('visible')) {
                hideTooltip();
            } else {
                showTooltip(badge);
            }
        });
        document.addEventListener('click', function(e) {
            if (!e.target.closest('#sticker-month-grid') && !e.target.closest('#sticker-tooltip')) {
                hideTooltip();
            }
        });

        // ---- Pack selector ----
        stickerPanel.querySelectorAll('.sticker-pack-btn').forEach(function(btn) {
            btn.addEventListener('click', function() {
                const pack = btn.dataset.pack;
                if (!pack) return;
                currentPack = pack;
                // Persist via form POST
                const form = document.createElement('form');
                form.method = 'POST';
                form.action = '/calendar/sticker-preferences';
                form.style.display = 'none';
                const csrfInput = document.createElement('input');
                csrfInput.type = 'hidden';
                csrfInput.name = (document.querySelector('meta[name="_csrf_param"]') || {}).content || '_csrf';
                csrfInput.value = (document.querySelector('meta[name="_csrf"]') || {}).content || '';
                form.appendChild(csrfInput);
                const packInput = document.createElement('input');
                packInput.type = 'hidden';
                packInput.name = 'stickerPack';
                packInput.value = pack;
                form.appendChild(packInput);
                // Do not redirect - submit via fetch so we stay on page
                fetch('/calendar/sticker-preferences', {
                    method: 'POST',
                    headers: {
                        'Content-Type': 'application/x-www-form-urlencoded',
                        [(document.querySelector('meta[name="_csrf_header"]') || {}).content || 'X-CSRF-TOKEN']:
                            (document.querySelector('meta[name="_csrf"]') || {}).content || ''
                    },
                    body: 'stickerPack=' + encodeURIComponent(pack) + '&redirect=%2Fcalendar',
                    credentials: 'same-origin'
                }).catch(() => {});

                stickerPanel.querySelectorAll('.sticker-pack-btn').forEach(function(b) {
                    b.classList.remove('active');
                    b.setAttribute('aria-pressed', 'false');
                });
                btn.classList.add('active');
                btn.setAttribute('aria-pressed', 'true');
                buildStickerGrid();
            });
        });

        // ---- Mode toggle ----
        function switchToMotivation() {
            isStickerMode = true;
            planningPanel.style.display = 'none';
            stickerPanel.style.display = 'block';
            btnPlanning?.classList.remove('active');
            btnPlanning?.setAttribute('aria-pressed', 'false');
            btnMotivation?.classList.add('active');
            btnMotivation?.setAttribute('aria-pressed', 'true');
            buildStickerGrid();
            localStorage.setItem('calendarStickerMode', '1');
        }

        function switchToPlanning() {
            isStickerMode = false;
            planningPanel.style.display = '';
            stickerPanel.style.display = 'none';
            btnPlanning?.classList.add('active');
            btnPlanning?.setAttribute('aria-pressed', 'true');
            btnMotivation?.classList.remove('active');
            btnMotivation?.setAttribute('aria-pressed', 'false');
            hideTooltip();
            localStorage.setItem('calendarStickerMode', '0');
        }

        btnMotivation && btnMotivation.addEventListener('click', switchToMotivation);
        btnPlanning && btnPlanning.addEventListener('click', switchToPlanning);

        // Restore last mode from localStorage
        if (btnPlanning && btnMotivation && localStorage.getItem('calendarStickerMode') === '1') {
            switchToMotivation();
        }

        // Re-render sticker grid when carousel navigates to a new month
        document.addEventListener('calendar:month-changed', () => {
            if (isStickerMode) buildStickerGrid();
        });
    }());
})();
