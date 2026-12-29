import assert from "node:assert/strict";
import { chromium } from "../playwright-local/node_modules/playwright/index.mjs";

const base = new URL(process.env.AUDIT_BASE_URL || "http://127.0.0.1:8081");
assert.ok(["localhost", "127.0.0.1"].includes(base.hostname) && base.protocol === "http:");
const browser = await chromium.launch();
const errors = [];
const requested = [];
try {
    const page = await browser.newPage({baseURL: base.origin, locale: "en-GB", serviceWorkers: "block"});
    page.setDefaultTimeout(6000);
    page.on("pageerror", error => errors.push(error.message));
    await page.route("**/*", route => {
        const url = new URL(route.request().url());
        requested.push(url.pathname);
        return url.origin === base.origin ? route.continue() : route.abort();
    });

    for (const [width, lang, colorScheme] of [
        [320, "de", "light"], [390, "en", "dark"], [862, "cy", "light"],
        [1030, "ar", "dark"], [1152, "pl", "light"], [1196, "fr", "dark"],
        [1538, "en", "light"]
    ]) {
        await page.setViewportSize({width, height: width < 390 ? 600 : 860});
        await page.emulateMedia({colorScheme, reducedMotion: "reduce"});
        const result = await page.goto("/?lang=" + lang);
        assert.equal(result.status(), 200);
        await page.evaluate(() => document.fonts.ready);
        assert.equal(await page.locator("html.dark").count(), Number(colorScheme === "dark"));
        assert.equal(await page.locator(".control-light, #chatFab, #charlieWelcome, #siteTour").count(), 0);
        assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), "overflow at " + width);
        const collisions = await page.evaluate(() => {
            const rects = [".nav-brand-link", ".desktop-nav .navsurface__track", ".language-selector__trigger", ".nav-login-cta", "#siteNavButton"]
                .map(selector => [selector, document.querySelector(selector)?.getBoundingClientRect()])
                .filter(([, rect]) => rect?.width).sort((a, b) => a[1].left - b[1].left);
            return rects.filter(([, rect], i) => rect.left < 0 || rect.right > innerWidth ||
                (i && rect.left < rects[i - 1][1].right - 1)).map(([name]) => name);
        });
        assert.deepEqual(collisions, [], "header overlap " + width + " " + collisions);
        await page.locator("[data-language-selector] summary").first().click();
        const panel = page.locator(".language-selector__panel").first();
        const bounds = await panel.boundingBox();
        assert.ok(bounds.x >= 0 && bounds.x + bounds.width <= width + 1, "language panel " + width);
        const input = page.locator("[data-language-search]").first();
        await input.fill("cymraeg");
        assert.equal(await page.locator("[data-language-option]:visible").count(), 1);
        await page.keyboard.press("Escape");
        assert.equal(await input.inputValue(), "");
        await page.keyboard.press("Escape");
        assert.equal(await panel.isVisible(), false);
        if (width <= 1030) {
            const menuButton = page.locator("#siteNavButton");
            await menuButton.click();
            await page.locator("#siteNavMenu.is-open").waitFor({state: "visible"});
            await page.keyboard.press("Escape");
            assert.equal(await menuButton.getAttribute("aria-expanded"), "false");
        }
        await page.locator(".home-actions .home-button--primary").hover();
        assert.equal(await page.locator(".control-light.is-lit").count(), 0);
    }
    assert.ok(!requested.some(url => /logo-experience.bundle|sculpture\.glb|chat\.js|site-tour/.test(url)));

    await page.emulateMedia({reducedMotion: "no-preference"});
    await page.reload();
    await page.evaluate(() => document.fonts.ready);
    await page.waitForTimeout(650);
    const primary = page.locator(".home-actions .home-button--primary");
    const box = await primary.boundingBox();
    for (const x of [5, box.width - 6, 3, box.width - 4]) await primary.hover({position: {x, y: 20}});
    const glow = primary.locator(".control-light.is-lit");
    await glow.waitFor();
    await page.waitForFunction(() => {
        const light = document.querySelector(".control-light.is-lit");
        return light && parseFloat(light.style.getPropertyValue("--edge-x")) > light.clientWidth - 5;
    });
    assert.deepEqual(await primary.boundingBox(), box);
    await page.mouse.wheel(0, 250);
    await glow.waitFor({state: "detached"});
    await page.mouse.move(0, 0);
    for (const role of ["trainer", "gym", "client"]) {
        await page.locator('[data-home-role="' + role + '"]').click();
        const tab = page.locator("#workspace-tab-" + role);
        assert.equal(await tab.getAttribute("aria-selected"), "true");
        assert.ok(await tab.evaluate(e => e === document.activeElement));
        const content = page.locator("#workspace-" + role);
        assert.ok(await content.isVisible());
        assert.ok(await content.locator('a[href*="/signup"]').count() > 0);
        await page.evaluate(() => window.scrollTo({top: 0, behavior: "instant"}));
    }
    await page.locator("#workspace-tab-client").focus();
    await page.keyboard.press("End");
    assert.ok(await page.locator("#workspace-gym").isVisible());
    await page.keyboard.press("ArrowLeft");
    assert.ok(await page.locator("#workspace-trainer").isVisible());
    await page.locator("#workspace-tab-gym").hover();
    assert.ok(await page.locator("#workspace-trainer").isVisible(), "pointer travel must not replace the choice");
    await page.mouse.move(0, 0);
    const principles = page.locator("[data-standard-tab]");
    await principles.first().press("ArrowDown");
    assert.equal(await principles.nth(1).getAttribute("aria-selected"), "true");
    await principles.nth(1).press("ArrowLeft");
    assert.equal(await principles.first().getAttribute("aria-selected"), "true");
    assert.deepEqual(errors, []);
    console.log("Guest controls passed at seven widths, across six languages, both themes and motion preferences.");
} finally {
    await browser.close();
}
