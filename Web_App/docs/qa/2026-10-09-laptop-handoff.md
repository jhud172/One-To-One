# Laptop handoff — 9 October 2026

## Web finish plan — 15 December 2026

The Codex Goal for the web finish uses Crystal-Powers-OneToOne `main` at
`79802658` as its baseline. The existing `Web_App/.refact/` directory belongs
to the workspace. Implementation targets Web_App and preserves the shared
`/api/mobile/**` contract.

| Batch | Weight | Local acceptance |
| --- | ---: | --- |
| B00 | 15% | Complete Java suite passes with current MVC wiring, fixtures and security checks. |
| B01 | 20% | Synthetic signup, login, verification, resend and reset show truthful delivery and recovery states and branch by role. |
| B02 | 25% | Pending coach work takes precedence over library shares. Client completion and intentionally shared feedback reach the assigning coach, with foreign and inactive relationship checks. |
| B03 | 15% | Gym affiliation, memberships, applicant review and support handoffs pass with ownership checks, safe retries and accurate notice states. |
| B04 | 10% | Public and operational screens pass narrow and desktop task, focus, reflow, reduced-motion and targeted accessibility checks. |
| B05 | 15% | Fresh frontend and Java checks, cross-role browser journeys and release QA pass together. |

Count a batch only after its acceptance passes. Reuse the local H2 seed for UI
checks and isolated PostgreSQL for migration or concurrency checks.

### Local evidence

- B00 passed the repaired baseline with 1,110 Gradle tests and no failures or skips.
- B01 passed its nine focused Java tests and browser checks with disabled mail,
  a loopback SMTP double and console SMS. Recovery and signup captures are under
  `output/playwright/general/finish-web-b01`. New recovery strings use the
  British English text in other locales pending translation review.
- B03 passed 41 focused Java tests and browser handoffs for affiliation, gym
  application, professional review and support. Concurrent synthetic price
  submissions wrote one history event on isolated PostgreSQL 17.
- B02 passed the integrated trainer-to-client workout journey with a library
  share present. Completion and explicitly shared feedback were visible to the
  assigning trainer. Private notes remained private and a gym account received
  HTTP 403. The V11 to V12 upgrade retained the prior assignment and kept
  feedback sharing disabled.
- B04 passed targeted Axe, keyboard and reflow checks on the combined build.
  The first price at 390 px moved from roughly 1,400 px down the page to 625 px
  in the local simulation preview. Before and after captures are under
  `output/playwright/web-finish`.

- B05 passed on the final package. Gradle ran 1,113 tests across 220 suites with
  zero failures, errors or skips. The frontend build, eight Node tests and all 42
  localisation bundles passed. The browser gate passed 88 responsive cases, 22
  Axe cases, six Slow 4G/4× CPU journeys and six Lighthouse journeys with zero
  findings. The same package passed synthetic coaching, verification recovery,
  gym-to-platform support, permission and simulated subscription checks.
- The public hero uses the smaller WebP poster and starts 3D on interaction.
  Keyboard activation passed with and without WebGL. Median throttled public
  LCP moved from 8,032 ms to 1,948 ms. The client dashboard starts with stable
  Action Hub geometry and measured median CLS of 0.001, from 0.241.

All local batches B00–B05 passed for **100% verified**. The loopback preview at
`http://127.0.0.1:18371` uses disposable H2, simulated payments, console SMS and
disabled outbound email. Review the [responsive and Axe report](../../output/playwright/web-finish/release-complete-responsive/report.md)
and [performance report](../../output/playwright/web-finish/release-complete-performance/report.md).

### B06 external launch gates

Confirm the launch scope for trainer booking, gym membership currency, and any
optional OAuth or AI provider. Assign primary and backup monitoring and security
owners and approve the production topology. Revalidate the candidate in
authorised staging with Stripe test mode, test email and SMS delivery, Flyway
upgrade and recovery, durable uploads, monitoring and rollback. Confirm the
public domain used for canonical URLs and share previews. Review public
policies against the approved launch scope and approve release separately.

This commit preserves the current web/native Version 2.0 work, design assets, screenshots, checks and page-by-page audit. The rebuild is unfinished. The saved desktop goal is currently paused; continue the existing scope on the laptop rather than treating this as a finished release.

## Pick up the repository

The branch is `main`, remote `https://github.com/jhud172/One-To-One.git`. In an existing clean laptop checkout run `git pull --ff-only origin main`. Keep any laptop changes safe before pulling.

Read `Web_App/AGENTS.md`, the [page checklist](../audits/one-to-one-v2-design-workflow-usability-audit-2026-10-01.md), [prepared checkpoint](2026-10-03-v2-prepared-checkpoint.md), [implementation record](2026-10-01-v2-implementation.md) and [system overview](../System-Overview.md).

## Current stopping point

- W136/W137 gym operations and trainer roster are implemented locally: owned aggregate counts, bounded roster, multiple-gym preservation, private latest reviews, retained native notes and account/calendar disclosures. Eighteen accepted focused checks and eight inspected captures are recorded. Full acceptance stays open.
- W138 membership catalogue is implemented locally: product cards, whole-gym totals, literal search/status filters, ten/ten/six stable paging for the 26-row fixture, grouped subscriber counts and native deactivation. Every membership route checks actual gym ownership. Status updates refresh under a row lock, preserving a newer stored price and existing subscribers.
- Latest accepted W138 gate: sixteen checks across three suites, fourteen catalogue and twenty-eight shared roster/dashboard locale renders, cache `20261004v6m`, exact package proof and five inspected captures. Tests/build were run on **4 October**, not again for this handoff. The [portable receipt](evidence/2026-10-04-gym-membership-checkpoint.json) records these results.
- Local H2 preview fixtures, build logs, helper scripts, generated runtime output, `.env`, uploads, dependencies and IDE settings are ignored. The labelled extra QA products/trainers/screenshots do not imply those records exist in a fresh laptop database. Meaningful integration test fixtures are in committed test source. Configure local secrets separately if required; a provider-free local run needs no production secrets.

## Continue next

1. Finish W139 membership creation/editing. The metadata edit path still saves a previously read entity: apply the same lock/refresh approach used by status changes so editing details cannot overwrite a newer price. Preserve price/billing-period protection, subscribers, validation and draft/context recovery. Improve the editor and inspect its actual states.
2. Finish W140/W141 price-change and history design/workflows: effective-date clarity/timezone, audit state, duplicate submission, no-subscriber state, deterministic bounded history and truthful notification/delivery wording. Keep email/provider tests mocked or provider-free.
3. Fix the shared floating quick-actions launcher overlapping a lower membership-card action on tablet. Mobile duplicate launchers are already suppressed; preserve the existing dock destinations and keyboard behaviour.
4. Continue every remaining numbered web page and native Android surface in the audit. Existing W107 authored technique/equipment/media/model, W114/W115 context/notification, W133 hosted provider and all full role/state/zoom/no-script/back/refresh/device gaps remain open. Do not check whole-product acceptance from source or build success alone.

## Local commands

Use Java 21 and the repository's pinned Node setup. From `Web_App`:

```powershell
npm ci
npm run build:frontend
.\gradlew.bat bootRun --args='--spring.profiles.active=local --server.port=8081 --app.email.provider=none --app.sms.provider=console --app.ai.enabled=false'
```

After subsequent source/template changes, build changed assets first, then run `.\gradlew.bat reloadLocalPreview` in another terminal and wait for a fresh `Started OneToOneApplication` log before refreshing. Read the normal startup guide for environment details.

Relevant focused checks, when the next changes require them:

```powershell
.\gradlew.bat test --tests '*GymMembershipCatalogueIntegrationTest' --tests '*GymAdminMembershipControllerTest' --tests '*GymRosterWorkflowIntegrationTest' bootJar --console=plain
node tools/i18n/check-bundle-parity.mjs
```

For Android, use Android Studio and `Phone-App/application`; start with `gradlew.bat assembleDebug` once the SDK is configured. No new native-device acceptance was established during the latest web milestones. No production deployment is requested by this handoff.

## Laptop continuation — 9 October 2026

Latest: the [W140/W141 continuation](2026-10-09-v2-membership-price-history.md) adds displayed-price review, consistent London effective dates, due-price metadata preservation and stable bounded history with explicit currency/future context. The persistent completion goal is active. Continue with controlled notification preview/failure evidence and the shared tablet collision, then remaining web/native and Q01–Q10 gaps. Focused checks do not imply whole-page or release acceptance.

Work has resumed. The [fresh W139 checkpoint](2026-10-09-v2-membership-editor.md) supersedes the metadata-edit stopping point above. W139.3 is accepted with fourteen focused checks and selected editor evidence; full page/release acceptance is still open. The next implementation slice is W140/W141 price change/history, followed by the shared tablet launcher collision and all earlier gaps. Prior 4 October results above remain historical.
