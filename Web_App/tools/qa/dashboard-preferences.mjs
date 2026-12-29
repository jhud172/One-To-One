import assert from "node:assert/strict";
import { chromium } from "../playwright-local/node_modules/playwright/index.mjs";

const origin = new URL(process.env.AUDIT_BASE_URL || "http://127.0.0.1:8081");
if (origin.protocol !== "http:" || !["127.0.0.1", "localhost"].includes(origin.hostname)) {
    throw new Error("This check only supports the local seeded profile.");
}
const browser = await chromium.launch();
try {
    const page = await browser.newPage({
        baseURL: origin.origin, viewport: { width: 1440, height: 844 },
        locale: "en-GB", reducedMotion: "reduce", serviceWorkers: "block"
    });
    const errors = [];
    page.setDefaultTimeout(8000);
    page.on("pageerror", error => errors.push(error.message));
    await page.route("**/*", route => new URL(route.request().url()).origin === origin.origin
        ? route.continue() : route.abort());
    await page.goto("/login");
    await page.locator("#username").fill(process.env.AUDIT_USERNAME);
    await page.locator("#password").fill(process.env.AUDIT_PASSWORD);
    await page.locator("#loginForm button[type=submit]").click();
    await page.waitForURL("**/dashboard**");
    await page.evaluate(() => document.fonts.ready);
    const track = page.locator("#platformPanelTrack");
    await track.locator(".platform-panel__action").first().waitFor();
    const rtl = await track.evaluate(el => getComputedStyle(el).direction === "rtl");
    assert.equal(await page.evaluate(() => scrollY), 0);

    for (const width of [390, 320, 375, 450, 500, 720, 768, 862, 1030, 1196, 1538]) {
        await page.setViewportSize({width, height: 844});
        await page.waitForTimeout(250);
        const problems = await track.evaluate(rail => {
            const bounds = rail.getBoundingClientRect();
            return Array.from(rail.children).filter(item => {
                const rect = item.getBoundingClientRect();
                if (rect.right <= bounds.left + 1 || rect.left >= bounds.right - 1) return false;
                return rect.left < bounds.left - 1 || rect.right > bounds.right + 1
                    || item.scrollWidth > item.clientWidth + 2;
            }).map(el => el.dataset.action);
        });
        assert.deepEqual(problems, [], "Clipped shortcuts at " + width);
        await track.evaluate((el, sign) => el.scrollTo({left: sign * el.scrollWidth, behavior: "instant"}), rtl ? -1 : 1);
        assert.ok(await track.evaluate(el => {
            const last = el.lastElementChild.getBoundingClientRect();
            const box = el.getBoundingClientRect();
            return last.right <= box.right + 1 && last.left >= box.left - 1;
        }), "Last shortcut must be reachable at " + width);
        await track.evaluate(el => el.scrollTo({left: 0, behavior: "instant"}));
    }

    await page.locator('[data-action-tab="all"]').click();
    assert.equal(await page.locator('[data-action-tab="all"]').getAttribute("aria-selected"), "true");
    await page.locator('[data-action-tab="recommended"]').click();
    const days = page.locator("[data-week-day-button]");
    assert.equal(await days.count(), 7);
    const selected = page.locator("#weekOpenDayLink");
    await days.nth(1).click();
    assert.equal(await selected.getAttribute("href"), await days.nth(1).getAttribute("href"));
    await days.nth(1).press(rtl ? "ArrowRight" : "ArrowLeft");
    assert.equal(await selected.getAttribute("href"), await days.first().getAttribute("href"));
    await page.locator('.cd-week-panel a[href="/calendar?view=week"]').click();
    await page.waitForURL("**/calendar?view=week*");
    await page.locator('.calendar-week-card[data-status="today"]').waitFor();
    assert.deepEqual(errors, []);
    console.log("Dashboard shortcuts, next action, seven-day selection and week navigation passed.");
} finally {
    await browser.close();
}
