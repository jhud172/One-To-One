import assert from "node:assert/strict";
import { chromium } from "../playwright-local/node_modules/playwright/index.mjs";

const origin = new URL(process.argv[2] || "http://127.0.0.1:8080");
assert.ok(["localhost", "127.0.0.1"].includes(origin.hostname), "Run against a local test service.");
const browser = await chromium.launch();
try {
  const page = await browser.newPage({ viewport: { width: 390, height: 844 }, serviceWorkers: "block" });
  page.setDefaultTimeout(6000);
  const submissions = [];
  await page.route("**/*", route => {
    const request = route.request();
    if (request.method() === "POST") submissions.push(new URL(request.url()).pathname);
    return request.method() === "GET" && new URL(request.url()).origin === origin.origin
      ? route.continue() : route.abort();
  });
  const invalid = page.locator('input[aria-invalid="true"]:visible');
  const focused = () => page.evaluate(() => document.activeElement.id);
  const checkFeedback = async count => {
    assert.equal(await invalid.count(), count);
    assert.ok(await invalid.evaluateAll(fields => fields.every(field =>
      field.getAttribute("aria-describedby").split(" ").some(id => {
        const error = document.getElementById(id);
        return error?.classList.contains("auth-field__error") && !error.hidden
          && error.textContent.trim() && !error.textContent.includes("??");
      }))));
  };

  for (const role of ["client", "trainer", "gym"]) {
    await page.goto(new URL("/signup/" + role, origin).href);
    const first = role === "gym" ? "gymName" : "email";
    assert.ok((await page.locator("#" + first).boundingBox()).y < 680);
    await page.locator("[data-auth-next]").first().click();
    await checkFeedback(role === "client" ? 2 : 4);
    assert.equal(await focused(), first);
    if (role !== "client") continue;

    await page.fill("#email", "broken");
    await page.fill("#username", "xx");
    await checkFeedback(2);
    await page.fill("#email", "local@example.test");
    await page.fill("#username", "local_tester");
    await checkFeedback(0);
    await page.press("#username", "Enter");
    await page.fill("#password", "short");
    await page.fill("#confirmPassword", "different");
    await page.locator('[data-auth-step].is-active button[type="submit"]').click();
    await checkFeedback(2);
    await page.fill("#password", "different");
    await checkFeedback(0);
    await page.locator("[data-auth-back]:visible").click();
    assert.equal(await page.inputValue("#username"), "local_tester");
  }

  await page.goto(new URL("/login", origin).href);
  await page.emulateMedia({ reducedMotion: "reduce" });
  for (const role of ["Client", "Trainer", "Gym"]) {
    await page.click("#loginRole" + role);
    await page.click('#loginForm button[type="submit"]');
    const first = role === "Gym" ? "gymUsername" : "username";
    await checkFeedback(role === "Client" ? 2 : 3);
    assert.equal(await focused(), first);
    await page.fill("#" + first, "test");
    await checkFeedback(role === "Client" ? 1 : 2);
    await page.fill("#" + first, "");
  }
  assert.deepEqual(submissions, []);

  const verification = await browser.newPage();
  await verification.clock.install();
  await verification.setContent(
    '<form data-verification-resend-form data-cooldown-seconds="30"><button data-verification-resend-button></button></form>');
  await verification.addScriptTag({ path: "src/main/resources/static/js/core/verification-resend.js" });
  assert.ok(await verification.locator("button").isDisabled());
  await verification.clock.fastForward(31000);
  assert.ok(await verification.locator("button").isEnabled());
  console.log("Account feedback, step navigation and resend timing passed.");
} finally {
  await browser.close();
}
