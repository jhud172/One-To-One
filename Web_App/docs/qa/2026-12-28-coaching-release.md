# One-to-One coaching release

## Goal

Help someone choose a verified trainer, pick up where they left off after sign-in and get to their first workout. Make it easy to see what Premium buys and manage renewal. Keep the public site fast and the signed-in tools focused on the next action. Deliver a verified web release with rollback evidence.

The platform is UK-first. Only enabled, verified trainers belong in public results. One client can have one active coach. Keep payments inside the platform, feedback private by default and the mobile API compatible.

## Discovery prompt

> Work read-only. Confirm the One-To-One repository, branch, remote SHA, worktree changes, applicable instructions and the running service before drawing conclusions. Read the existing handoff, audit checklist, CI workflow, Render blueprints and current code. Separate local, staging and production evidence.
>
> Trace a guest from the homepage through the directory, comparison, trainer profile, sign-in and verification. Follow a client request through the trainer response, assigned workout, completion and consent to share feedback. Follow Premium from price display through checkout, payment failure, recovery and cancellation. Inspect the gym roster and support queues with the right roles.
>
> Check each step for a missing action, unsupported commercial claim, wrong account, keyboard trap, inaccessible state or avoidable network request. Compare a photo-led coaching page against the existing interactive mark with identical copy and screen sizes. Record the first trainer and price positions at mobile width. For revenue, propose testable hypotheses and name the evidence needed. Never manufacture a result.
>
> Return a prioritised table of routes, observed problems, source paths, dependencies, fixes and acceptance tests. Keep provider and ownership decisions separate from local development.

## Implementation prompt

> Use the accepted discovery findings and the batches below. Work in an isolated checkout based on the verified remote and reviewed web changes. Preserve unrelated work and the shared API. Give independent owners distinct files for the shared shell, authentication, billing and role dashboards. One integrator owns localisation, generated bundles and the final package. Use the pinned Java and Node toolchains and lockfiles. Do not edit compiled assets as the source of truth.
>
> Open on content. Remove the welcome, tour, replay controls, unsolicited chat and eager history requests. Retain optional Help, genuine account history, separate notifications and existing entitlement checks. Keep obsolete tour URLs harmless. Respect system appearance, explicit preferences and reduced motion. Preserve the interactive sculpture behind a deliberate action.
>
> Make trainer choice the first public action. Use listed trainers and visible reviews. Preserve comparison through sorting and filtering. Keep trainer selection through authentication with a short expiry and recheck before showing the profile. Never submit a request on return. Use the same price data at checkout and on the pricing page. Block duplicate purchases by current subscribers. Hold one pending checkout per member, preserve its original terms on a retry and reconcile late billing events against the linked subscription. Never grant a plan based solely on a browser return or profile form. Show disabled, demo and hosted provider states honestly.
>
> Give each role a useful next step based on its own data. Check loading, empty, denied, failed, retry, back and refresh states. Verify the integrated package with the checks below. Fix regressions at their source, document any remaining risk and count only accepted work. Keep blocked weight in the denominator.

## Production prompt

> Check the exact remote head, deployment branch, service identity, current live SHA, canonical domain, database schema and rollback destination. Review every staged path for scope and private content. Push only the verified candidate to the authorised repository and confirm the remote SHA and required Release gate. Never bypass branch protection.
>
> Before promotion, verify that the existing target is production and confirm rollback ownership, durable uploads, migration compatibility, restore evidence, provider test lifecycles and the public terms for the services actually sold. Use sandbox data for provider tests. Never substitute staging for production, incur charges or use real customer data for a test.
>
> Promote the tested commit only within the authorised release. Confirm remote deployment status, readiness, public HTTP responses, metadata and the principal journeys on the intended hostname. Revert to the last known good application if a release regression appears. Preserve additive schema changes until a tested data-safe rollback is available. If a dependency is missing, state what failed and continue all independent checks. Report candidate, CI, staging and live results separately.

## Acceptance ledger

| Batch | Weight | Acceptance evidence |
| --- | ---: | --- |
| Inventory | 10% | Branch, prior work, public routes, role boundaries, existing service evidence and release risks recorded |
| Direct entry | 15% | No tour, replay, floating launcher or chat resources on ordinary routes. Optional Help works for guests and members |
| Trainer choice | 20% | Visible filters, shortlist up to three, recoverable selection, explicit review, expired and unlisted trainer checks |
| Subscriptions | 15% | Consistent prices and benefits, existing-plan guards, provider verification, retry, overdue and renewal management tests |
| Role workflows | 15% | Client assignment, trainer review, gym queue filters and admin tickets checked with appropriate permissions |
| Quality | 15% | Clean package, complete suite, localised templates, browser journeys, accessibility and measured performance |
| Release | 10% | Scoped remote SHA, CI acceptance, provider and data readiness, verified deployment and rollback path |

## Evidence from 28 December 2026

The release branch starts from `79802658` on `main`. Commit `aa1bdbcb` isolates 127 pre-existing website files reviewed for the release. The comparison below uses this local web baseline. Neither the mobile project nor unrelated workspace settings are part of the release.

| Check | Observed locally |
| --- | --- |
| Homepage at 390 × 844 | Median transfer fell from 528,202 to 336,833 bytes across three fresh Chromium sessions per package, a 36.2% reduction. Requests fell from 30 to 28. No chat, tour, 3D bundle or model loaded on entry. |
| Directory at 390 × 844 | First trainer card moved from 960 to 478 px from the top. The price moved from 1,167 to 705 px. Both were visible without scrolling on the tested phone layout. |
| Guest and client | Chromium passed at 390 and 1,366 px. Checked the opt-in 3D view and focus return, filters, empty results, comparison across filters, clearing, Help, sign-in to the selected trainer without automatic submission and the obsolete tutorial URL. Comparison also worked at 320 px with JavaScript disabled. |
| Other roles | Checked 15 dashboard links for trainers, gyms and administrators. At 320, 390 and 1,440 px there was no horizontal page overflow. Queue filters opened on the expected records. |
| Packages and copy | Both npm installs used their lockfiles. The frontend build, six 3D clock tests, two DOM safety tests and all 42 localisation bundle checks passed. Template extraction found no missing eligible copy. The local JAR matched all 498 source assets, templates and properties checked. |
| Packaged browser gate | Passed 96 responsive cases, 24 axe cases with no serious or critical findings, six throttled journeys and six Lighthouse checks. Median homepage LCP was 1,772 ms across three Slow 4G samples with 4× CPU slowdown. CLS was zero. |
| Lighthouse | Performance scores were 92 for the homepage, 96 for sign-in, 79 for the client, 91 for the trainer and gym and 95 for the administrator. All six scored 100 for accessibility and best practices. Both public pages scored 100 for SEO. The earlier concurrent run missed the performance floor on two pages. The repeat used the original thresholds after deferring off-screen images. |
| Browser timing | All 1,153 Java tests passed locally and the [Linux build](https://github.com/jhud172/One-To-One/actions/runs/52291417280) passed Java before stopping at the directory count. A split HTML response reproduced zero cards when the click returned and two once loading finished. The test now waits for the document, records the rendered directory and still requires two verified trainers. |
| Localisation | Checked the homepage, directory, pricing and Help at 390 px in Welsh, German and Arabic. No horizontal page overflow occurred. The initial visual pass found an English rate suffix. The package check now selects each language and verifies the rendered currency, unit and text direction. |
| Database rehearsal | A disposable loopback PostgreSQL 17.12 cluster ran V1 through V11 using the Flyway dependencies from the JAR. With a synthetic assignment in place, V12 applied once. Old and new rows defaulted to private and explicit opt-in worked. The repeat applied zero migrations. A V11 dump restored into a separate empty database, then upgraded to V12 with the feedback preserved and private. Both databases were removed. This does not establish that production can be restored. |
| Java | The first local run passed 1,149 tests in 223 suites. All 55 payment tests passed after the webhook change. The [first branch run](https://github.com/jhud172/One-To-One/actions/runs/52290311424) and its local repeat exposed two outdated expectations among 1,153 tests. All 40 focused tests passed on the follow-up, including the exact Node pin, workflow and shared versioned trainer photo. The packaged browser journey also confirmed a single photo download and translated prices in the three tested languages. Use the run for the latest SHA for final acceptance. New hosted checkouts require the provider key and webhook signing secret. Local simulation and existing subscription management retain their separate paths. |

These are local measurements on synthetic data. Each transfer sample includes the navigation and completed resources 650 ms after load. The checks use a local database and simulated payments. Template key parity does not establish translation quality. Use the [Release gate history](https://github.com/jhud172/One-To-One/actions/workflows/release-gate.yml?query=branch%3AJames%2Fone-to-one-coaching-upgrade) for the clean Linux checkout and packaged browser tests.

The initial release check identified only staging. The later hosting inspection below supersedes that finding. The deployment blueprints alone do not identify a live production service. The policies linked from checkout still require approved copy. The current terms pages show that review is pending.

## Reproduce locally

Run from `Web_App` with Java 21, Node 22.22.2 and npm 11.11.0. Use a disposable local checkout without live provider settings. The test card provider switch below belongs only to the loopback preview.

```powershell
npm ci
npm ci --prefix tools/playwright-local
npm run build:frontend
npm run test:dom
npm run test:3d
npm run i18n:check
.\gradlew.bat test bootJar --no-daemon
java -jar build/libs/one-to-one.jar --spring.profiles.active=local --server.address=127.0.0.1 --server.port=18429 --app.site.base-url=http://127.0.0.1:18429 --app.email.provider=none --app.sms.provider=console --app.ai.enabled=false --app.payments.stripe.secret-key=false
```

In a second PowerShell session with the repository Playwright runtime installed, run the following against the same package.

```powershell
$env:AUDIT_BASE_URL = 'http://127.0.0.1:18429'
node tools/qa/coaching-journey.mjs
npm run qa:release
```

Keep screenshots and raw reports in ignored `output/playwright` folders. Never publish cookies, contact details, account histories or provider configuration. The December 15 local handoff is historical evidence. Its preview URL and results do not identify this build.

## Measuring the outcome

Compare visits to the directory, trainer profile reviews, explicit requests, accepted coaching relationships and first completed workouts. For Premium, compare checkout starts with confirmed activations, overdue payments and cancellations. Report the denominator and the time window. Use authorised aggregate data only. A click is not a sale. No revenue change has been measured.

## Release dependencies

The documented staging readiness endpoint responded with HTTP 200. The production decision in [Phase 4](../../../PHASE4_PRODUCTION_READINESS.md) still requires confirmed ownership, topology and provider evidence. The [staging runbook](../phase4-staging-runbook.md) describes staging only. Confirm the public base URL before trusting share links. Validate V12 and V13 on the target schema before serving the candidate. Keep feedback private for existing workouts. Reconcile older open payment sessions and drain previous instances before enabling checkout on the new version.

The [first accepted web candidate](https://github.com/jhud172/One-To-One/actions/runs/52292696355) passed the full Release gate at `3cce1709`. Its Linux report recorded 96 responsive checks, 24 axe checks, six throttled journeys and six Lighthouse runs with no findings. The homepage scored 95 for performance, 100 for accessibility, best practices and SEO, and 1,612 ms median LCP under the gate’s Slow 4G simulation. These results belong to that build.

## Premium checkout follow-up

The V13 change replaces the five-minute plan-specific key. Read the [migration and rollback notes](../../src/main/resources/db/migration/postgresql/README.md) before promoting any build that includes it.

- One account holds one pending hosted checkout. The application commits the reservation before contacting Stripe, then uses the same attempt ID and original return URLs after an uncertain outcome. A different plan requires confirmed expiry of the original session. If there is no session reference after 23 hours, further automated creation stops pending reconciliation.
- The browser return, successful asynchronous payment notification and a member retry can confirm a paid checkout. Completion alone grants no access. Account, subscription, session, plan, amount, currency and period must match. A stale response for a replaced subscription cannot change its successor.
- For a linked invoice or subscription notification, check the current provider record against the stored customer and subscription. A late failure must not undo a successful retry, and an old success must not reinstate an overdue account. A failed provider lookup leaves the event available for retry.
- Simulation requires an explicitly enabled local or test profile and the literal demo switch. Hosted checkout requires the payment key, webhook signing secret and GBP pricing. The current hosted URL check expects the standard Stripe Checkout hostname. Verify this against the intended provider configuration.
- The final local build passed 1,257 Java tests in 224 suites with no skips. The 159 billing checks include 12 transactional checkout scenarios and delayed invoice notifications in both directions. The packaged coaching journey and monthly and annual subscriber checks passed in Chromium. Mocked provider responses and local databases establish application behaviour. A Stripe sandbox remains necessary for delivery, timing and live account configuration.

A local PostgreSQL 17.12 rehearsal used the release JAR and Flyway against disposable data. A V12 backup restored into a fresh database, V13 applied and a repeat migration made no changes. One JVM reserved a checkout, the database restarted and another JVM recovered the same checkout. Two confirmations left one subscription and no pending attempt. Existing private feedback and explicit sharing choices survived. The temporary database was stopped and removed.

In staging, check a simultaneous monthly and yearly submission, a dropped provider response, an abandoned session, delayed and duplicate callbacks, renewal failure, cancellation and recovery. Confirm the expected subscription count from provider records. Verify the old checkout is no longer payable before accepting a different plan. Record the deployment SHA, schema, results and rollback owner without storing real account details in this repository.

## Hosting verification and memory correction

Read-only service inspection on 28 December identified the existing production service on main and its separate manual staging service. Production was serving c0b12cbb with successful migrations through V11. Staging was serving fcf33145 with migrations through V7. Both readiness checks returned HTTP 200 and UP. These are the previous builds. Seven consecutive production deploys exceeded the 512 MiB memory limit.

With the original release JAR and the Render profile, a local PostgreSQL 17.12 rehearsal from V11 failed during Hibernate query validation even with a 216 MiB heap. The parser exhausted memory while creating the user repository. The updated roster uses a single affiliation join and the most recent review for each trainer and gym. The 13 gym roster and affiliation integration tests passed, including ended affiliations and a second gym.

The corrected package ran with the Docker entry point's JVM flags, a 160 MiB heap and a temporary database. The first startup applied V12 and V13. Readiness took 26.3 seconds on the first start and 20.7 seconds after restarting the JVM. Each run served six public routes and 60 requests with five concurrent clients. Peak Windows working sets were 397.9 and 397.5 MiB. These figures describe a local exercise with no external providers. The database was stopped and removed.

The Release gate now runs `bash tools/qa/render-startup.sh` after packaging. It tests the Docker runtime stage against disposable PostgreSQL 18, with 512 MiB of container memory and no swap allowance. It checks startup, migration history, six public routes and a restart. A passing build must still be verified on the intended host.

The production instance had no attached disk. Preserve any existing uploads before replacing it. Keep the existing card encryption key, storage boundaries and older application artefact for recovery. Leave the additive database changes intact on rollback and reconcile any pending hosted sessions before reopening checkout.

## Recovery and provider checks

The [Linux container check](https://github.com/jhud172/One-To-One/actions/runs/52362750762) for ddd426cf passed under the hard memory limit. All 1,257 local Java checks passed for that revision. The existing hosted migration checksums were compared with the scripts packaged in the JAR. The staging checksums matched V1 through V7 and the production checksums matched V2 through V11. Production V1 is a baseline record.

With synthetic PostgreSQL data, the roster included legacy and active affiliations, omitted ended and pending ones and used the latest review when submission times matched. A local rebuild of c0b12cbb restarted on V13 using the same temporary encryption key as its successor. The previous build passed readiness, six public pages and a further 60 requests. This exercises application rollback without downgrading the database. It cannot restore an unmounted filesystem or reverse a provider transaction.

The staging runbook identifies an invalid provider placeholder. Premium, signed webhooks and merchandise now reject that placeholder before contacting the payment provider. Simulated merchandise purchases require the same explicit local or test configuration as simulated subscriptions. Check provider delivery separately with authorised test accounts. A disabled payment route is never evidence of a completed sale.

The focused run passed all 235 billing and merchandise tests. The updated Render package also migrated a disposable staging schema from V7 to V13, leaving the local public schema and its test record unchanged. With placeholder keys, pricing showed a temporary outage and support link, with no demo or hosted checkout links. Readiness and six guest routes passed.

## Production release and sign-in check

James approved an exception to the backup-owner and second-person review requirements for this website update only. Payments stay off. The existing hosting plan, database, credentials and storage settings are unchanged. No additional spend was authorised. This exception does not cover a paid launch.

The production service is [One_To_One](https://dashboard.render.com/web/srv-d58jiuv5r7bs738o9jp0) on main. Both [1to-one.com](https://1to-one.com/) and www had verified certificates. The latter redirected to the apex. The live instance reported no directories for the four upload categories. New uploads remain vulnerable to instance replacement without persistent storage. The existing card key was present and required. Stripe was disabled. SMTP configuration was present. No external message or payment was sent.

Render showed three days of point-in-time database recovery. Prior deploy `dep-dafuqdh5efls73b8q7rg` ran c0b12cbb. The later commit 79802658 had failed to deploy. Keep the key and both additive migrations on application rollback. Database restoration is a separate operation and affects staging too.

The [main check](https://github.com/jhud172/One-To-One/actions/runs/52374219690) passed on 6b239a41. Render reported [the first production deployment](https://dashboard.render.com/web/srv-d58jiuv5r7bs738o9jp0/deploys/dep-dcpbvieq1p3s73e9f14g) live at 20:04 UTC. Startup took 69 seconds. Production moved from V11 to V13 with both checksums matching staging. Readiness passed. Guest browser checks found HTTP 500 at login on both hostnames.

The shared social sign-in fragment was identical in c0b12cbb and 6b239a41. Thymeleaf interpreted two double underscores in the same class expression as preprocessing syntax. The correction keeps shared classes in HTML and appends one provider modifier. The regression test covers an available provider and a disabled one on login and both registration pages, including client and trainer return roles. Check the public and Render hostnames at phone and desktop widths after promotion. A green readiness check alone does not demonstrate sign-in.

In a loopback comparison using the same synthetic provider settings, login and both registration forms returned 500 on 6b239a41 and 200 on c3d3bb64. All 19 authentication tests passed. Keyboard checks switched between client, trainer and gym at 320, 390 and 1,366 px. The gym view hid social sign-in. The visual check exposed dark button backgrounds against the light theme. Using the account theme colours restored the light and dark divider, button, hover and disabled text contrast to at least 6.5 to 1 in Chromium at 390 px.

## Next goal for paid launch and retention

Make it possible to complete one paid checkout, start coaching and come back for the next session with confidence. Track external acceptance independently of local implementation. Verify each step in an approved sandbox before promotion.

1. **One open Premium checkout per member (35%).** The local implementation is in the V13 follow-up. Verify the reservation, retry and replacement behaviour in the provider sandbox. Prove simultaneous monthly and annual checkouts, delayed callbacks, provider failure and recovery across restarts. No scenario may create two billable subscriptions.
2. **Launch checks (30%).** Verify the target domain, approved policies, provider events, delivery, database restore, durable uploads and rollback. Rehearse a cancellation and renewal failure with test credentials. Retain evidence without private payloads.
3. **A reliable route to the first workout (25%).** Show actual trainer availability where supplied, handle time zones and stale slots and keep the existing request route when there is no schedule. Follow a request through acceptance, a first assignment and private completion. Provide a clear return to the next scheduled session.
4. **Evidence of value (10%).** Compare the authorised aggregate counts above over equivalent periods. Check that staff, test accounts and repeated attempts do not inflate results. Keep raw personal data and workout content out of reports.
