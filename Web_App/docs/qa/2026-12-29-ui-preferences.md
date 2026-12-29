# One-to-One UI preferences review

29 December 2026 · Local review build · `James/one-to-one-coaching-upgrade` · base `7a94f134f`

The changes are in the One-To-One-Web-Upgrade checkout. The original checkout, its pending work and the previous production verification record are intact. This round made no commit, push, staging change, production deployment, provider change or purchase.

## What changed

| Area | Changes and checks |
| --- | --- |
| Public site | A coaching photograph frames the first action, Compare trainers. The three role links select the matching registration route. Removed sample counts and the payment benefit from these panels. Checked role selection, keyboard navigation, direction changes, a trainer registration link and the optional 3D view. The homepage opens without Charlie, a tour, a chat request or an eager model download. |
| Shared controls | Centred the guest links, separated controls on small phones and kept language search on screen. The primary buttons stay still while a light follows the pointer. Keyboard focus, touch and reduced motion have separate handling. Checked the signed-in shortcut strip at 11 widths from 320 to 1538 px. |
| Accounts | Registration and login validate individual fields. The verification countdown uses the server’s remaining interval. Profile card visibility and order are per account in this browser. Changing display options does not change trainer permissions. The calendar link opens the correct settings drawer. |
| Dashboard | Users can switch between Recommended and All, select the next seven days, see the next open task and open the weekly calendar. Workouts without a stored time show no invented time. Tested weather interactions with a local fixture covering midnight and seven daily highs. |
| Calendar | Month navigation retains two neighbouring months on each side. Week navigation preserves the selected date and completed tasks, including after Back and Forward. The preview links to task details and waits for the server to confirm completion. Simulated rejection, success and an unavailable week followed by a retry. Past plans without progress show Missed. |
| Training | The vault links to public exercises, personal workouts and custom exercises. Exercise filtering, favourites, the schedule drawer and both drag and tap placement were exercised. Overview and Focus share the same workout fields. |
| Notes and shortcuts | Both Notes editors have a colour picker beside the title. Tested formatting and folder deletion confirmation without deleting a folder. Quick Actions takes a name and task separately and keeps drafts after failed saves. Checked local creation, reordering and search, with simulated limit and error responses. |

## Verification

The preview uses the local Spring profile on loopback with synthetic accounts, no live payment keys and no outbound verification messages. Credentials and session data are excluded from this record. The earlier deployment approval covered only that release.

- The frontend build, core and bundle rebuilds, 24 JavaScript syntax checks, 37 Node tests, `npm run i18n:check` and `git diff --check` passed. The localisation check covers key and placeholder parity for 42 bundles. The added message keys cover 14 languages. Language parity alone does not establish translation quality.
- Java initially flagged the absence of detailed future workout fixtures and checks tied to the old hover behaviour and colour radio buttons. The tests now use matching schedule records, verify that a completed workout is skipped, require deliberate tab selection and check the selected value on the enabled colour control. The full Gradle run passed 1,282 tests in 224 suites with no skips.
- Local Chromium checks covered the guest journey, no-JavaScript homepage, trainer selection through sign-in, pricing in multiple languages, both themes, reduced motion, account validation, the dashboard-to-week journey, calendar navigation and failure recovery. The weather responses and Notes autosave were simulated. Phone widths used browser emulation.
- The final isolated build differs from the preceding role-panel build only in `static/js/public/public-page.js`, where the coaching standards keyboard handler now determines its own direction. The final guest test exercises both arrow axes. All 564 source resources included in the final JAR match the checkout byte for byte.

### Final package checks

The two runs of `npm run qa:release` used the same final preview on port 18438. The first ran `--checks responsive,axe` and covered 96 responsive cases and 24 accessibility scans. The second ran `--checks performance,lighthouse` across six journeys. Neither reported a finding. Reports are in `output/playwright/preferences/preview-layout/report.md` and `output/playwright/preferences/preview-speed/report.md`.

| Local route | Lighthouse performance | Accessibility | Best practices | SEO |
| --- | ---: | ---: | ---: | ---: |
| Homepage | 92 | 100 | 100 | 100 |
| Login | 96 | 100 | 100 | 100 |
| Client | 78 | 100 | 100 | Not scored |
| Trainer | 90 | 100 | 100 | Not scored |
| Gym | 88 | 100 | 100 | Not scored |
| Administrator | 92 | 100 | 100 | Not scored |

The homepage median largest contentful paint was 2.22 seconds with zero cumulative layout shift in the separate browser performance run. The client dashboard had the lowest Lighthouse performance score. These measurements describe a local Windows build running alongside automated checks. They do not establish a change in production speed.

The final wrapper build at `build/libs/one-to-one.jar` and the running preview both passed archive integrity checks. All 1,993 entries matched byte for byte. Archive timestamps differed, so their whole-file hashes differ.

## Evidence and reproduction

The local JAR is `output/playwright/preferences/One-to-One-Preview.jar`. Its SHA-256 is `cd1af4f0ecb95d3678829fc09e70936bfb3fbcf60c3ea669910a15431e2385c6`. Review files under `output/playwright/preferences/` are local, ignored by Git and may include synthetic test records. The source of truth for rebuilding is the checkout.

Use Node 22.22.x, npm 11.11.x, Java 21 and the Gradle wrapper. Run `npm run build:frontend`, `npm run i18n:check`, `node --test tools/qa/*.test.mjs tools/brand/animation-clock.test.mjs` and `.\gradlew.bat test bootJar` from Web_App. With the seeded local application running, set `AUDIT_BASE_URL` to its loopback URL. The dashboard and calendar checks also use the seeded client through `AUDIT_USERNAME` and `AUDIT_PASSWORD`.

| Run | Evidence |
| --- | --- |
| `node tools/qa/ui-preferences.mjs` and `node tools/qa/coaching-journey.mjs` | `final-preview-guest.log`, `final-preview-coaching.log`, `preview-homepage.png`, `preview-mobile-home.png`, `preview-role.png` |
| `node tools/qa/account-preferences.mjs <local-url>` | `final-preview-account.log` |
| `node tools/qa/dashboard-preferences.mjs` and `node tools/qa/calendar-preferences.mjs` | `final-preview-toolbar.log`, `final-calendar-recovery.log` |
| Additional local scripts for Notes, Quick Actions and Training | `final-final-notes.log`, `final-final-quick.log`, `final-retry-training.log`. The exercise scope assertion now waits for the custom library page to load. |

One browser test initially read the exercise filter while the next page was still loading. After waiting for the custom library URL and its load event, the original assertion and subsequent exercise and workout checks passed. These extra signed-in checks ran on the role-panel build. The final package repeated the public route tests, dashboard, calendar and account journeys, including the keyboard fix.

## Product boundaries

The earlier request to remove unsolicited Charlie UI takes precedence over the widget preference. Help stays available on demand. This pass leaves payment processing off and preserves the existing subscription, permission and workout data models. It does not add monthly schedule storage, automatic personal record detection, a new coach messaging service or a cross-device profile layout. The existing production upload storage risk remains unresolved. Live delivery providers and physical devices were not tested.
