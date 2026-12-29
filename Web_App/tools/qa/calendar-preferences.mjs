import assert from "node:assert/strict";
import { chromium } from "../playwright-local/node_modules/playwright/index.mjs";

const origin = new URL(process.env.AUDIT_BASE_URL || "http://127.0.0.1:8081");
if (origin.protocol !== "http:" || !["127.0.0.1", "localhost"].includes(origin.hostname)) {
  throw new Error("Calendar checks only support the local seeded profile.");
}
const browser = await chromium.launch({ headless: true });
try {
  const page = await browser.newPage({
    baseURL: origin.origin, viewport: { width: 1440, height: 900 }, reducedMotion: "reduce"
  });
  page.setDefaultTimeout(6000);
  const errors = [];
  const fragments = [];
  page.on("pageerror", error => errors.push(error.message));
  page.on("request", request => {
    const url = new URL(request.url());
    if (url.pathname === "/calendar/month-fragment") fragments.push(url.search);
  });
  await page.route("**/*", route => new URL(route.request().url()).origin === origin.origin
    ? route.continue() : route.abort());
  await page.goto("/login");
  await page.locator("#username").fill(process.env.AUDIT_USERNAME);
  await page.locator("#password").fill(process.env.AUDIT_PASSWORD);
  await page.locator("#loginForm button[type=submit]").click();
  await page.waitForURL(url => url.pathname !== "/login");
  await page.goto("/calendar?view=month&month=12&year=2026");
  await page.waitForLoadState("networkidle");
  const pane = key => page.locator(`[data-pane-center="true"][data-pane-key="${key}"]`).waitFor();
  const checkWidth = async width => {
    await page.setViewportSize({ width, height: 900 });
    assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
  };
  await pane("2026-12");
  assert.equal(await page.locator('script[src*="/js/calendar/month.js"]').count(), 1);
  assert.equal(fragments.length, 4);
  assert.equal(new Set(fragments).size, 4);
  await page.locator("#month-next").click();
  await pane("2027-01");
  await page.locator("#month-expand-toggle").click();
  await page.locator(".calendar-neighbour .calendar-mini-grid").first().waitFor();
  assert.equal(await page.locator("[data-month-pane]").count(), 1);
  await page.locator('.calendar-neighbour[data-offset="-1"]').click();
  await pane("2026-12");
  await page.goBack();
  await pane("2027-01");
  await page.locator("#month-expand-toggle").click();
  await page.locator("#month-carousel").focus();
  const rtl = await page.locator("#month-carousel").evaluate(el => getComputedStyle(el).direction === "rtl");
  await page.keyboard.press(rtl ? "ArrowRight" : "ArrowLeft");
  await pane("2026-12");
  for (const width of [1538, 1030, 862, 390, 320]) await checkWidth(width);
  await page.locator("#month-carousel").scrollIntoViewIfNeeded();
  const box = await page.locator("#month-carousel").boundingBox();
  const y = Math.max(box.y + 20, 200);
  await page.mouse.move(rtl ? 55 : 260, y);
  await page.mouse.down();
  await page.mouse.move(rtl ? 260 : 55, y, { steps: 8 });
  await page.mouse.up();
  await pane("2027-01");
  await page.locator("#month-prev").click();
  await pane("2026-12");
  await page.locator("#month-next").evaluate(button => {
    button.click();
    button.click();
    document.getElementById("month-prev").click();
  });
  await pane("2027-01");
  await page.locator("#month-prev").click();
  await pane("2026-12");
  await checkWidth(1440);
  // Simulate a past task without posting any changes to the seeded database.
  const checkCompletion = async () => {
    const item = await page.evaluate(() => {
      const card = document.querySelector('.calendar-day-card[data-day-link][data-progress]');
      Object.assign(card.dataset, {isPast: "true", progress: "missed", finished: "0", total: "1"});
      const task = document.createElement("div");
      task.tabIndex = 0;
      task.setAttribute("role", "button");
      task.setAttribute("aria-controls", "preview-card");
      task.className = "calendar-item";
      task.textContent = "Fixture task";
      Object.assign(task.dataset, {type: "task", id: "90001", title: "Fixture task", completed: "false", date: "2026-12-01"});
      card.appendChild(task);
      return task.dataset.id;
    });
    const task = page.locator('.calendar-item[data-id="' + item + '"]');
    const popover = page.locator("#preview-card");
    const action = popover.locator('[data-preview-action="complete"]');
    const status = () => task.evaluate(el => [el.dataset.completed, el.closest("[data-progress]").dataset.progress]);
    let attempts = 0;
    const endpoint = "**/calendar/day/*/toggle-complete";
    await page.route(endpoint, route => ++attempts === 1
      ? route.fulfill({status: 403, body: ""})
      : route.fulfill({json: {success: true, completed: true}}));
    await task.press("Enter");
    await popover.locator('a[href="/calendar/task/90001"]').waitFor();
    await action.click();
    await popover.locator('[role="alert"]').waitFor();
    assert.deepEqual(await status(), ["false", "missed"]);
    await page.keyboard.press("Escape");
    await task.press("Enter");
    await action.click();
    await action.waitFor({state: "detached"});
    assert.deepEqual(await status(), ["true", "complete"]);
    assert.equal(attempts, 2);
    await page.keyboard.press("Escape");
    await page.unroute(endpoint);
  };
  await checkCompletion();
  const fragment = "**/calendar/week-fragment?*";
  await page.route(fragment, route => route.fulfill({ status: 503, body: "" }));
  await page.goto("/calendar?view=week");
  await checkCompletion();
  const slider = page.locator("#week-slider");
  const start = await slider.getAttribute("data-week");
  await page.locator("#week-next").click();
  await page.locator('.calendar-jump-status.is-error.is-visible').first().waitFor();
  assert.equal(await slider.getAttribute("data-week"), start);
  assert.equal(await slider.getAttribute("aria-busy"), null);
  await page.unroute(fragment);
  await page.locator("#week-next").click();
  await page.waitForFunction(initial => document.getElementById("week-slider").dataset.week !== initial, start);
  const next = await slider.getAttribute("data-week");
  const waitWeek = week => page.locator('#week-slider[data-week="' + week + '"]').waitFor();
  await page.goBack();
  await waitWeek(start);
  await page.goForward();
  await waitWeek(next);
  await page.goBack();
  await waitWeek(start);
  assert.equal(await page.locator('.calendar-item[data-id="90001"]').getAttribute("data-completed"), "true");
  const card = page.locator('.calendar-week-card[data-status="today"]');
  await card.waitFor();
  const target = await card.getAttribute("data-day-link");
  const event = card.locator('.calendar-item[data-type="occurrence"]').first();
  if (await event.count()) {
    await event.press("Enter");
    await page.locator("#preview-card [data-preview-action]").first().waitFor();
    await page.keyboard.press("Escape");
    await page.locator("#preview-card").waitFor({ state: "hidden" });
  }
  await card.locator(".calendar-day-header").click({ position: { x: 4, y: 5 } });
  await page.waitForURL(url => url.pathname === target);
  await page.waitForFunction(() => document.querySelector("[data-main-progress]")?.dataset.state);
  assert.equal(await page.evaluate(() => window.scrollY), 0);
  await page.locator("[data-progress-breakdown]").waitFor({ state: "attached" });
  await checkWidth(390);
  await page.locator("#tab-btn-tasks").click();
  assert.equal(await page.locator("#tab-btn-tasks").getAttribute("aria-selected"), "true");
  await page.locator('[data-day-navigation="next"]').click();
  await page.waitForURL(url => url.pathname !== target);
  await page.locator('[data-day-navigation="prev"]').click();
  await page.waitForURL(url => url.pathname === target);
  assert.deepEqual(errors, []);
  console.log("Calendar month, week and day journey passed.");
} finally {
  await browser.close();
}
