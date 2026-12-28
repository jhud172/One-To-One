import assert from "node:assert/strict";
import fs from "node:fs/promises";
import path from "node:path";
import { chromium } from "../playwright-local/node_modules/playwright/index.mjs";

const origin = new URL(process.env.AUDIT_BASE_URL || "http://127.0.0.1:8081");
if (origin.protocol !== "http:" || !["127.0.0.1", "localhost"].includes(origin.hostname)) {
  throw new Error("This journey uses the seeded local profile only.");
}
const out = path.resolve("output/playwright/release-gate/coaching");
await fs.mkdir(out, { recursive: true });
const browser = await chromium.launch({ headless: true });
const errors = [];
const shots = [];
const checkPage = async (page, name) => {
  await page.waitForLoadState("load");
  await page.evaluate(() => document.fonts.ready);
  assert.equal(await page.locator("#chatFab, #charlieWelcome, #siteTour, #siteTourSkip").count(), 0);
  const width = await page.evaluate(() => document.documentElement.scrollWidth);
  assert.ok(width <= page.viewportSize().width + 1, name + " overflowed to " + width);
  const file = name + "-" + page.viewportSize().width + ".png";
  await page.screenshot({ path: path.join(out, file) });
  shots.push(file);
};
async function visit(page, route) {
  const response = await page.goto(new URL(route, origin).href, { waitUntil: "load" });
  assert.equal(response.status(), 200, route);
}
async function journey(width) {
  const mobile = width < 768;
  const page = await browser.newPage({
    viewport: { width, height: mobile ? 844 : 900 },
    reducedMotion: mobile ? "reduce" : "no-preference",
    colorScheme: mobile ? "dark" : "light"
  });
  page.setDefaultTimeout(10000);
  page.on("pageerror", e => errors.push(e.message));
  const requested = [];
  page.on("request", req => requested.push(new URL(req.url()).pathname));
  await visit(page, "/");
  await checkPage(page, "home");
  const photo = await page.locator(".coaching-cover").evaluate(el => ({ src: el.src, width: el.naturalWidth }));
  assert.ok(photo.width > 0 && new URL(photo.src).searchParams.has("v"));
  assert.equal(await page.locator("#workspace-trainer img").first().evaluate(el => el.src), photo.src);
  assert.equal(requested.filter(url => url.endsWith("/role-trainer.webp")).length, 1);
  assert.ok(!requested.some(url => /logo-experience.bundle|sculpture\.glb|chat\.js|assistant\.css|site-tour/.test(url)));
  if (mobile) {
    await page.locator("#siteNavButton").click();
    await page.locator("#siteNavMenu a[href='/pricing']").first().waitFor({ state: "visible" });
    await page.keyboard.press("Escape");
    assert.equal(await page.locator("#siteNavButton").getAttribute("aria-expanded"), "false");
  } else {
    assert.ok(await page.locator(".desktop-nav a[href='/explore']").first().isVisible());
  }
  const launch = page.locator("[data-logo-open]");
  await launch.focus();
  await page.keyboard.press("Enter");
  await page.locator('[data-logo-experience][data-expanded="true"][data-ready]').waitFor({state:"attached"});
  await checkPage(page, "connections");
  await page.locator("[data-logo-close]").click();
  assert.ok(await launch.evaluate(el => el === document.activeElement));
  await page.locator(".home-actions .home-button--primary").click();
  // A click can return after headers arrive, before the server-rendered cards are parsed.
  await page.waitForURL(url => url.pathname === "/explore", { waitUntil: "load" });
  const cards = page.locator(".guest-trainer-card");
  await checkPage(page, "directory");
  const count = await cards.count();
  assert.ok(count >= 2, "Local fixture needs two verified coaches, found " + count + " after page load");
  const filter = page.locator(mobile ? ".guest-directory__mobile-filters" : ".guest-directory__desktop-filters");
  assert.ok(await filter.isVisible(), "Directory filters must be visible");
  const coach = cards.first().locator("a[href^='/login?coach=']");
  const coachId = new URL(await coach.getAttribute("href"), origin).searchParams.get("coach");
  for (const index of [0, 1]) {
    await cards.nth(index).locator(".coach-compare__link").click();
    await page.locator(".coach-compare article").nth(index).waitFor();
  }
  assert.equal(await page.locator(".coach-compare article").count(), 2);
  await checkPage(page, "comparison");
  if (mobile) await filter.locator("summary").click();
  await filter.locator("[name=location]").fill("No such training location");
  await filter.locator("button[type=submit]").click();
  await page.locator(".guest-directory__empty").waitFor();
  assert.equal(await page.locator(".coach-compare article").count(), 2);
  await page.locator(".guest-directory__empty a").click();
  await cards.first().waitFor();
  assert.equal(await page.locator(".coach-compare article").count(), 2);
  await page.locator(".coach-compare__heading button").click();
  await page.waitForLoadState("load");
  await cards.first().waitFor();
  assert.equal(await page.locator(".coach-compare").count(), 0);
  assert.ok(!requested.some(url => /chat\.js|assistant\.css|site-tour/.test(url)));
  await visit(page, "/faq");
  await page.locator("#askForHelp").click();
  await page.locator("#chatInput").waitFor();
  await page.waitForLoadState("load");
  assert.equal(await page.locator("#chatProChatBtn, #chatNotificationsToggle2").count(), 0);
  await page.locator("#helpQuestions button").first().click();
  assert.ok((await page.locator("#chatInput").inputValue()).length > 0);
  assert.ok(!requested.includes("/chat/ask"));
  await checkPage(page, "help");
  await visit(page, "/explore");
  await coach.click();
  await page.locator("#username").fill("demo_client");
  await page.locator("#password").fill(process.env.AUDIT_PASSWORD || "Demo123!");
  await page.locator("#loginForm button[type=submit]").click();
  await page.waitForURL(url => url.pathname === "/trainers/" + coachId + "/profile");
  assert.equal(await page.locator("#request-trainer").count(), 1);
  assert.ok(!requested.some(url => url.endsWith("/request")));
  const name = await page.locator("#request-trainer h1").boundingBox();
  assert.ok(name && name.y >= 0 && name.y + name.height < page.viewportSize().height,
    "The selected trainer name must remain visible after sign-in");
  await checkPage(page, "coach-review");
  await visit(page, "/tutorial?tour=start");
  assert.equal(new URL(page.url()).pathname, "/dashboard");
  await checkPage(page, "dashboard");
  await visit(page, "/faq?ask=true");
  await page.locator("#chatInput").waitFor();
  assert.equal(await page.locator("#chatProChatBtn, #chatNotificationsToggle2").count(), 2);
  await page.close();
}
try {
  for (const width of [390, 1366]) await journey(width);
  const plain = await browser.newPage({ javaScriptEnabled: false, viewport: { width: 320, height: 720 } });
  await visit(plain, "/explore");
  await plain.locator(".guest-trainer-card .coach-compare__link").first().click();
  await plain.locator(".coach-compare").waitFor();
  await checkPage(plain, "without-script");
  await plain.close();
  for (const [code, unit] of [["cy", "y sesiwn"], ["de", "pro Einheit"], ["ar", "للجلسة"]]) {
    const page = await browser.newPage({ viewport: { width: 390, height: 844 }, reducedMotion: "reduce" });
    page.setDefaultTimeout(10000);
    page.on("pageerror", error => errors.push(error.message));
    await visit(page, "/");
    await page.locator(".language-selector__trigger:visible").first().click();
    await page.locator('[data-language-option="' + code + '"]:visible').first().click();
    await page.locator('html[data-lang="' + code + '"]').waitFor();
    await page.waitForLoadState("load");
    await visit(page, "/explore");
    assert.equal(await page.locator("html").getAttribute("dir"), code === "ar" ? "rtl" : "ltr");
    const price = await page.locator(".guest-trainer-card__price p").first().innerText();
    assert.ok(price.includes("£") && price.includes(unit), code + " trainer price was not localised");
    await checkPage(page, "directory-" + code);
    await page.close();
  }
  assert.deepEqual(errors, []);
  console.log("Coaching journey passed at 390 and 1366 px, plus 320 px without JavaScript and Welsh, German and Arabic prices.");
} finally {
  await fs.writeFile(path.join(out, "checks.json"), JSON.stringify({ shots, errors }, null, 2));
  await browser.close();
}
