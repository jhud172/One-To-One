document.addEventListener("DOMContentLoaded", () => {
    const view = document.querySelector('.calendar-week-view');
    if (!view || view.dataset.initialised) return;
    view.dataset.initialised = 'true';
    let hideTimer;

    const preview = document.getElementById("preview-card");
    if (!preview) return;

    let hoverTimer = null;
    let closeTimer = null;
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

        preview.style.left = left + "px";
        preview.style.top = top + "px";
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

    function showPreview(item) {
        clearTimeout(hideTimer);
        preview.classList.remove("hidden");
        preview.classList.remove("opacity-0");
        requestAnimationFrame(() => {
            positionPreviewAtItem(item);
            preview.classList.add("opacity-100");
        });
    }

    function hidePreview() {
        clearTimeout(hideTimer);
        clearTimeout(hoverTimer);
        clearTimeout(closeTimer);
        preview.classList.remove("opacity-100");
        preview.classList.add("opacity-0");

        hideTimer = setTimeout(() => {
            preview.classList.add("hidden");
            activeItem = null;
        }, 180);
    }

    function renderPreview(item) {
        preview.innerHTML = buildCalendarPreviewHtml(item, preview);
    }

    let previewDelegated = false;
    let longPressTimer = null;
    function bindPreviewDelegation() {
        if (previewDelegated) return;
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
                renderPreview(item);
                showPreview(item);
            }, 500);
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
                renderPreview(item);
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

    preview.addEventListener("mouseenter", () => clearTimeout(closeTimer));
    preview.addEventListener("mouseleave", () => {
        closeTimer = setTimeout(() => hidePreview(), 250);
    });

    preview.addEventListener('click', (event) => {
        const actionEl = event.target.closest('[data-preview-action]');
        if (!actionEl || !activeItem) return;
        handlePreviewAction(actionEl, event);
    });

    window.addEventListener('resize', () => {
        if (preview.classList.contains('hidden') || !activeItem) return;
        positionPreviewAtItem(activeItem);
    });

    const slider = document.getElementById("week-slider");
    const track = document.getElementById("week-slider-track");
    const prevLink = document.getElementById("week-prev");
    const nextLink = document.getElementById("week-next");
    const weekRangeEl = document.getElementById("week-range");
    const weekRangeYearEl = document.getElementById("week-range-year");
    const weekRedirectInput = document.getElementById("week-redirect");
    const jumpTodayBtn = document.getElementById("week-jump-today");
    const jumpDateInput = document.getElementById("week-jump-date");
    const jumpDateBtn = document.getElementById("week-jump-date-go");
    const jumpNextWorkoutBtn = document.getElementById("week-jump-next-workout");
    const jumpTaskInput = document.getElementById("week-jump-task");
    const jumpTaskBtn = document.getElementById("week-jump-task-go");
    const jumpStatusEl = document.getElementById("week-jump-status");
    const jumpControls = [jumpTodayBtn, jumpDateInput, jumpDateBtn, jumpNextWorkoutBtn, jumpTaskInput, jumpTaskBtn].filter(Boolean);
    let jumpActionInProgress = false;
    const currentSlot = track?.querySelector('[data-week-pane-slot="current"]');
    const prevSlot = track?.querySelector('[data-week-pane-slot="prev"]');
    const nextSlot = track?.querySelector('[data-week-pane-slot="next"]');

    const hasSlider = slider && track && prevLink && nextLink && currentSlot && prevSlot && nextSlot;
    if (!hasSlider) {
        attachPreviewHandlers(document);
        attachDayCardNavigation(document);
        return;
    }

    // Only the selected week may contain keyboard targets.
    [prevSlot, nextSlot].forEach(slot => {
        slot.setAttribute('inert', '');
        slot.setAttribute('aria-hidden', 'true');
    });

    const prefersReducedMotion = window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;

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
        const mm = String(date.getMonth() + 1).padStart(2, "0");
        const dd = String(date.getDate()).padStart(2, "0");
        return `${yyyy}-${mm}-${dd}`;
    }

    function parseIsoDateInput(value) {
        if (!value || !/^\d{4}-\d{2}-\d{2}$/.test(value)) return null;
        const [year, month, day] = value.split("-").map((part) => parseInt(part, 10));
        if (!Number.isFinite(year) || !Number.isFinite(month) || !Number.isFinite(day)) return null;
        return new Date(year, month - 1, day);
    }

    function getCurrentPane() {
        return currentSlot.querySelector('[data-week-pane]');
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

    function sortedCardsInPane(pane) {
        return Array.from(pane.querySelectorAll('.calendar-day-card[data-date]')).sort((a, b) => {
            return (a.dataset.date || '').localeCompare(b.dataset.date || '');
        });
    }

    function findDateCardInCurrentPane(dateIso) {
        const pane = getCurrentPane();
        if (!pane) return null;
        return pane.querySelector(`.calendar-day-card[data-date="${dateIso}"]`);
    }

    function weekDifference(fromWeekYear, fromWeek, toWeekYear, toWeek) {
        const fromStart = getIsoWeekStart(fromWeekYear, fromWeek);
        const toStart = getIsoWeekStart(toWeekYear, toWeek);
        return Math.round((toStart.getTime() - fromStart.getTime()) / (7 * 24 * 60 * 60 * 1000));
    }

    async function jumpToWeek(targetWeekYear, targetWeek) {
        return navigateTo({ weekYear: targetWeekYear, week: targetWeek });
    }

    function getCurrentWeekState() {
        return { weekYear: currentWeekYear, week: currentWeek };
    }

    async function restoreWeekState(state) {
        if (!state) return;
        if (currentWeekYear === state.weekYear && currentWeek === state.week) return;
        await jumpToWeek(state.weekYear, state.week);
    }

    function findNextWorkoutCard(pane, fromDateIso) {
        const cards = sortedCardsInPane(pane);
        return cards.find((card) => {
            const date = card.dataset.date || '';
            if (date < fromDateIso) return false;
            return !!card.querySelector('.calendar-item[data-type="workout"], .calendar-item[data-type="occurrence"], .calendar-grouped-item[data-type="occurrence"]');
        }) || null;
    }

    function findTaskCardByQuery(pane, query, fromDateIso) {
        const cards = sortedCardsInPane(pane);
        return cards.find((card) => {
            const date = card.dataset.date || '';
            if (date < fromDateIso) return false;
            return Array.from(card.querySelectorAll('.calendar-item[data-type="task"], .calendar-grouped-item[data-type="task"]')).some((item) => {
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
        const target = getIsoWeekFromDate(parsed);
        const reached = await jumpToWeek(target.weekYear, target.week);
        if (!reached) {
            setJumpStatus('Could not navigate to that date.', 'error');
            return;
        }
        const targetCard = findDateCardInCurrentPane(dateIso);
        if (!highlightJumpCard(targetCard)) {
            setJumpStatus('No day card found for that date.', 'error');
            return;
        }
        setJumpStatus(successMessage, 'success');
    }

    async function jumpToNextWorkout() {
        const fromDateIso = toLocalIsoDate(new Date());
        const initialState = getCurrentWeekState();
        let safety = 0;
        while (safety < 52) {
            const pane = getCurrentPane();
            if (pane) {
                const targetCard = findNextWorkoutCard(pane, fromDateIso);
                if (targetCard) {
                    highlightJumpCard(targetCard);
                    setJumpStatus('Jumped to next workout.', 'success');
                    return;
                }
            }
            if (!await go(1)) return;
            safety += 1;
        }
        await restoreWeekState(initialState);
        setJumpStatus('No upcoming workout found.', 'error');
    }

    async function jumpToTask() {
        const query = (jumpTaskInput?.value || '').trim().toLowerCase();
        if (!query) {
            setJumpStatus('Please enter a task name to search.', 'error');
            return;
        }
        const fromDateIso = toLocalIsoDate(new Date());
        const initialState = getCurrentWeekState();
        let safety = 0;
        while (safety < 52) {
            const pane = getCurrentPane();
            if (pane) {
                const targetCard = findTaskCardByQuery(pane, query, fromDateIso);
                if (targetCard) {
                    highlightJumpCard(targetCard);
                    setJumpStatus('Jumped to matching task.', 'success');
                    return;
                }
            }
            if (!await go(1)) return;
            safety += 1;
        }
        await restoreWeekState(initialState);
        setJumpStatus('No matching task found.', 'error');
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

    let heatmapCache = new Map();

    function heatClassFor(loadScore) {
        if (loadScore <= 0) return "heat-none";
        if (loadScore <= 3) return "heat-low";
        if (loadScore <= 7) return "heat-med";
        return "heat-high";
    }

    const weekStatsBar = document.getElementById("week-stats-bar");

    function updateWeekStatsBar(summaries) {
        if (!weekStatsBar) return;
        const workoutDays = summaries.filter((s) => s.hasWorkout).length;
        const daysWithNutrition = summaries.filter((s) => s.hasNutrition).length;
        const activeDays = summaries.filter((s) => s.loadScore > 0).length;
        const maxLoad = summaries.reduce((max, s) => Math.max(max, s.loadScore), 0);

        if (workoutDays === 0 && daysWithNutrition === 0 && activeDays === 0) {
            weekStatsBar.classList.add("hidden");
            return;
        }

        const bars = summaries.map((s) => {
            const pct = maxLoad > 0 ? Math.round((s.loadScore / maxLoad) * 100) : 0;
            const heatClass = heatClassFor(s.loadScore);
            return `<div class="calendar-week-stats-bar__day" aria-label="${s.date}: load ${s.loadScore}">
                <div class="calendar-week-stats-bar__fill ${heatClass}" style="height:${pct}%"></div>
            </div>`;
        }).join('');

        weekStatsBar.innerHTML = `
            <div class="calendar-week-stats-bar__meta">
                ${workoutDays > 0 ? `<span class="calendar-week-stat"><span class="calendar-icon-dot"></span> ${workoutDays} workout${workoutDays !== 1 ? 's' : ''}</span>` : ''}
                ${daysWithNutrition > 0 ? `<span class="calendar-week-stat"><svg class="calendar-week-stat__icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"><path d="M5 3v7"/><path d="M9 3v7"/><path d="M5 10h4"/><path d="M14 3c0 4 0 7 4 7v11"/></svg> ${daysWithNutrition} day${daysWithNutrition !== 1 ? 's' : ''} logged</span>` : ''}
                ${activeDays > 0 ? `<span class="calendar-week-stat"><span style="font-size:0.75rem">⚡</span> ${activeDays} active day${activeDays !== 1 ? 's' : ''}</span>` : ''}
            </div>
            <div class="calendar-week-stats-bar__chart" aria-hidden="true">${bars}</div>
        `;
        weekStatsBar.classList.remove("hidden");
    }

    function applySummaryToPane(pane, summaries, isCurrentPane) {
        if (!pane) return;
        const summaryMap = new Map(summaries.map((item) => [item.date, item]));

        pane.querySelectorAll(".calendar-day-card[data-date]").forEach((card) => {
            const date = card.getAttribute("data-date");
            const summary = summaryMap.get(date);
            const loadScore = summary ? summary.loadScore : 0;
            card.setAttribute("data-load", String(loadScore));
            card.classList.remove("heat-none", "heat-low", "heat-med", "heat-high");
            card.classList.add(heatClassFor(loadScore));

            const workoutIcon = card.querySelector(".calendar-icon-workout");
            const nutritionIcon = card.querySelector(".calendar-icon-nutrition");
            const prIcon = card.querySelector(".calendar-icon-pr");
            const prCount = card.querySelector("[data-pr-count]");

            if (workoutIcon) workoutIcon.classList.toggle("hidden", !(summary && summary.hasWorkout));
            if (nutritionIcon) nutritionIcon.classList.toggle("hidden", !(summary && summary.hasNutrition));

            if (prIcon) {
                const count = summary ? summary.prHitCount : 0;
                prIcon.classList.toggle("hidden", count <= 0);
                if (prCount) {
                    prCount.textContent = count > 1 ? String(count) : "";
                    prCount.classList.toggle("hidden", count <= 1);
                }
            }
        });

        if (isCurrentPane) {
            updateWeekStatsBar(summaries);
        }
    }

    async function fetchHeatmapSummary(start, end) {
        const activeCache = heatmapCache;
        const cacheKey = `${start}|${end}`;
        if (heatmapCache.has(cacheKey)) return heatmapCache.get(cacheKey);

        const url = new URL("/api/calendar/summary", window.location.origin);
        url.searchParams.set("start", start);
        url.searchParams.set("end", end);
        const res = await fetch(url, { credentials: "same-origin" });
        if (!res.ok) throw new Error(`Failed to load calendar summary: ${res.status}`);
        const data = await res.json();
        activeCache.set(cacheKey, data);
        return data;
    }

    async function updateHeatmapForPane(pane) {
        if (!pane) return;
        const week = parseInt(pane.getAttribute("data-week") || "", 10);
        const weekYear = parseInt(pane.getAttribute("data-week-year") || "", 10);
        if (!Number.isFinite(week) || !Number.isFinite(weekYear)) return;

        const startDate = getIsoWeekStart(weekYear, week);
        const endDate = new Date(startDate);
        endDate.setDate(startDate.getDate() + 6);
        const start = formatIsoDate(startDate);
        const end = formatIsoDate(endDate);

        try {
            const activeCache = heatmapCache;
            const summary = await fetchHeatmapSummary(start, end);
            if (activeCache !== heatmapCache || !pane.isConnected) return;
            applySummaryToPane(pane, summary, currentSlot.contains(pane));
        } catch (err) {
            console.error(err);
        }
    }

    function refreshHeatmaps() {
        const panes = [
            prevSlot.querySelector("[data-week-pane]"),
            currentSlot.querySelector("[data-week-pane]"),
            nextSlot.querySelector("[data-week-pane]")
        ].filter(Boolean);
        panes.forEach((pane) => {
            updateHeatmapForPane(pane);
        });
    }

    function keyFor(weekYear, week) {
        return `${weekYear}-W${String(week).padStart(2, "0")}`;
    }

    function getIsoWeekStart(weekYear, week) {
        const jan4 = new Date(weekYear, 0, 4);
        const day = jan4.getDay() === 0 ? 7 : jan4.getDay();
        const monday = new Date(jan4);
        monday.setDate(jan4.getDate() - (day - 1));
        const target = new Date(monday);
        target.setDate(monday.getDate() + (week - 1) * 7);
        return target;
    }

    function formatIsoDate(date) {
        return toLocalIsoDate(date);
    }

    function formatWeekRange(start, end) {
        const format = new Intl.DateTimeFormat(document.documentElement.lang || 'en-GB', { month: 'short', day: 'numeric' });
        return format.formatRange ? format.formatRange(start, end) : [start, end].map(date => format.format(date)).join(' - ');
    }

    function updateWeekHeaderAndStrip() {
        const start = getIsoWeekStart(currentWeekYear, currentWeek);
        const end = new Date(start);
        end.setDate(start.getDate() + 6);

        if (weekRangeEl) weekRangeEl.textContent = formatWeekRange(start, end);
        if (weekRangeYearEl) weekRangeYearEl.textContent = start.getFullYear() === end.getFullYear()
            ? String(start.getFullYear()) : [start.getFullYear(), end.getFullYear()].join(' / ');
        if (weekRedirectInput) {
            weekRedirectInput.value = `/calendar?view=week&week=${currentWeek}&weekYear=${currentWeekYear}`;
        }
    }

    function getIsoWeekFromDate(date) {
        const d = new Date(date);
        d.setHours(0, 0, 0, 0);
        d.setDate(d.getDate() + 3 - ((d.getDay() + 6) % 7));
        const weekYear = d.getFullYear();
        const week1 = new Date(weekYear, 0, 4);
        const week = 1 + Math.round(((d.getTime() - week1.getTime()) / 86400000 - 3 + ((week1.getDay() + 6) % 7)) / 7);
        return { weekYear, week };
    }

    function addWeeks(weekYear, week, delta) {
        const start = getIsoWeekStart(weekYear, week);
        start.setDate(start.getDate() + delta * 7);
        return getIsoWeekFromDate(start);
    }

    function weekPaneUrl(weekYear, week) {
        const url = new URL("/calendar/week-fragment", window.location.origin);
        url.searchParams.set("week", String(week));
        url.searchParams.set("weekYear", String(weekYear));
        return url.toString();
    }

    function parsePaneHtml(html) {
        const template = document.createElement("template");
        template.innerHTML = html.trim();
        return template.content.firstElementChild;
    }

    const cache = new Map();
    let currentWeek = parseInt(slider.dataset.week || "", 10);
    let currentWeekYear = parseInt(slider.dataset.weekYear || "", 10);
    if (!Number.isFinite(currentWeek) || !Number.isFinite(currentWeekYear)) {
        const now = getIsoWeekFromDate(new Date());
        currentWeek = now.week;
        currentWeekYear = now.weekYear;
    }

    const initialWeek = getCurrentWeekState();
    const weekFeedback = document.createElement('p');
    weekFeedback.className = 'calendar-jump-status is-error';
    weekFeedback.setAttribute('role', 'status');
    slider.before(weekFeedback);
    weekRangeEl?.setAttribute('aria-live', 'polite');
    let sequence = 0;
    let transition;
    const direction = getComputedStyle(slider).direction === 'rtl' ? -1 : 1;
    track.style.transform = 'translateX(' + (-33.333333 * direction) + '%)';

    // Cache live nodes so a saved task, its status and its event handlers travel together.
    async function ensureCached(weekYear, week) {
        const key = keyFor(weekYear, week);
        const entry = cache.get(key);
        if (entry) return entry.pane || entry.pending;
        const request = { controller: new AbortController() };
        cache.set(key, request);
        request.pending = (async () => {
            const timeout = setTimeout(() => request.controller.abort(), 12000);
            try {
                const res = await fetch(weekPaneUrl(weekYear, week), {
                    headers: { "X-Requested-With": "XMLHttpRequest" },
                    credentials: "same-origin",
                    signal: request.controller.signal
                });
                if (!res.ok || res.redirected) throw new Error('Week unavailable');
                const pane = parsePaneHtml(await res.text());
                if (!pane?.matches('[data-week-pane]') || Number(pane.dataset.week) !== week
                    || Number(pane.dataset.weekYear) !== weekYear || !pane.querySelector('[data-date]')) {
                    throw new Error('Unexpected calendar week');
                }
                attachDayCardNavigation(pane);
                request.pane = pane;
                return pane;
            } catch (error) {
                if (cache.get(key) === request) cache.delete(key);
                throw error;
            } finally {
                clearTimeout(timeout);
            }
        })();
        return request.pending;
    }

    function warmCache() {
        const keep = new Set([keyFor(currentWeekYear, currentWeek)]);
        for (const offset of [-1, 1, -2, 2]) {
            const target = addWeeks(currentWeekYear, currentWeek, offset);
            keep.add(keyFor(target.weekYear, target.week));
            // Failed preloads are retried when that week is requested.
            ensureCached(target.weekYear, target.week).catch(() => {});
        }
        for (const [key, request] of cache) {
            if (keep.has(key)) continue;
            request.controller?.abort();
            cache.delete(key);
        }
    }

    function updateNavHrefs() {
        const prev = addWeeks(currentWeekYear, currentWeek, -1);
        const next = addWeeks(currentWeekYear, currentWeek, 1);
        prevLink.href = `/calendar?view=week&week=${prev.week}&weekYear=${prev.weekYear}`;
        nextLink.href = `/calendar?view=week&week=${next.week}&weekYear=${next.weekYear}`;
    }

    function weekUrl() {
        const url = new URL(location.href);
        url.searchParams.set('view', 'week');
        url.searchParams.set('week', String(currentWeek));
        url.searchParams.set('weekYear', String(currentWeekYear));
        return url;
    }

    async function navigateTo(target, push = true) {
        const id = ++sequence;
        slider.setAttribute('aria-busy', 'true');
        weekFeedback.textContent = '';
        weekFeedback.classList.remove('is-visible');
        setJumpStatus('');
        try {
            const diff = weekDifference(currentWeekYear, currentWeek, target.weekYear, target.week);
            if (!diff) return true;
            const pane = await ensureCached(target.weekYear, target.week);
            if (id !== sequence) return false;
            hidePreview();
            const restoreFocus = currentSlot.contains(document.activeElement);
            currentSlot.replaceChildren(pane);
            currentWeek = target.week;
            currentWeekYear = target.weekYear;
            slider.dataset.week = String(currentWeek);
            slider.dataset.weekYear = String(currentWeekYear);
            if (restoreFocus) slider.focus({ preventScroll: true });
            updateNavHrefs();
            updateWeekHeaderAndStrip();
            if (push) history.pushState(getCurrentWeekState(), '', weekUrl());
            transition?.cancel();
            if (!prefersReducedMotion) {
                const inset = direction * Math.sign(diff) * 8;
                transition = currentSlot.animate?.([{ transform: 'translateX(' + inset + '%)' }, { transform: 'none' }],
                    { duration: 220, easing: 'ease-out' });
            }
            refreshHeatmaps();
            warmCache();
            return true;
        } catch {
            if (id === sequence) {
                if (!push) history.replaceState(getCurrentWeekState(), '', weekUrl());
                weekFeedback.textContent = slider.dataset.unavailable || 'Could not load that week. Please try again.';
                weekFeedback.classList.add('is-visible');
            }
            return false;
        } finally {
            if (id === sequence) slider.removeAttribute('aria-busy');
        }
    }

    function go(delta) {
        return navigateTo(addWeeks(currentWeekYear, currentWeek, delta));
    }

    prevLink.addEventListener("click", (e) => {
        if (e.button || e.ctrlKey || e.metaKey || e.altKey || e.shiftKey) return;
        e.preventDefault();
        go(-1);
    });

    nextLink.addEventListener("click", (e) => {
        if (e.button || e.ctrlKey || e.metaKey || e.altKey || e.shiftKey) return;
        e.preventDefault();
        go(1);
    });

    let swipe = null;
    slider.addEventListener("pointerdown", event => {
        if (!event.isPrimary || event.button || event.target.closest("a, button, input, textarea, select")) return;
        swipe = { x: event.clientX, y: event.clientY, id: event.pointerId };
    });
    slider.addEventListener("pointermove", event => {
        if (swipe?.id !== event.pointerId || swipe.horizontal) return;
        const dx = Math.abs(event.clientX - swipe.x);
        const dy = Math.abs(event.clientY - swipe.y);
        if (Math.max(dx, dy) < 10) return;
        if (dy >= dx) {
            swipe = null;
            return;
        }
        swipe.horizontal = true;
        slider.setPointerCapture(event.pointerId);
    });
    slider.addEventListener("pointerup", event => {
        if (swipe?.id !== event.pointerId) return;
        const delta = event.clientX - swipe.x;
        if (swipe.horizontal && Math.abs(delta) > 60) go((delta < 0 ? 1 : -1) * direction);
        swipe = null;
    });
    slider.addEventListener("pointercancel", () => { swipe = null; });

    slider.addEventListener("keydown", (e) => {
        if (e.key === "ArrowLeft") {
            e.preventDefault();
            go(-direction);
        } else if (e.key === "ArrowRight") {
            e.preventDefault();
            go(direction);
        }
    });

    window.addEventListener('popstate', () => {
        const params = new URLSearchParams(location.search);
        if (params.has('view') && params.get('view') !== 'week') return;
        const week = Number(params.get('week'));
        const weekYear = Number(params.get('weekYear'));
        navigateTo(week && weekYear ? { week, weekYear } : initialWeek, false);
    });

    document.addEventListener('calendar:completion', event => {
        // Only the live pane is authoritative. Discard stale summaries and speculative snapshots.
        heatmapCache = new Map();
        const date = parseIsoDateInput(event.detail?.date);
        const source = date && getIsoWeekFromDate(date);
        const sourceKey = source && keyFor(source.weekYear, source.week);
        const current = keyFor(currentWeekYear, currentWeek);
        for (const [key, request] of cache) {
            if (key === current || (sourceKey && sourceKey !== key)) continue;
            request.controller?.abort();
            cache.delete(key);
        }
        refreshHeatmaps();
    });

    const initialPane = getCurrentPane();
    if (initialPane) {
        cache.set(keyFor(currentWeekYear, currentWeek), { pane: initialPane });
        attachPreviewHandlers(currentSlot);
        attachDayCardNavigation(currentSlot);
    }
    updateWeekHeaderAndStrip();
    refreshHeatmaps();
    warmCache();
});
