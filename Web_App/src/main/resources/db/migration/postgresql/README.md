# PostgreSQL migrations

`V1__baseline_schema.sql` is the first Flyway baseline for a fresh PostgreSQL
database. It intentionally contains schema only and creates no user, role,
subscription or demonstration records.

For every later database change:

1. add a new `V{number}__short_description.sql` file;
2. never edit a migration that has run in a shared environment;
3. make the forward migration safe for the current application version;
4. add focused repository or integration coverage;
5. take and verify a staging backup before applying a destructive change.

Flyway Community migrations are forward-only. Repair a failed release with a
new forward migration. Restore a backup into a separate empty database when a
data rollback is required; do not attempt an in-place downgrade.

`V9__verification_evidence_and_history.sql` adds bounded private qualification
files and append-only review snapshots. It labels surviving legacy request state
without reconstructing overwritten history. Review the [evidence behaviour and
retention limits](../../../../../../docs/verification-evidence.md) before staging
acceptance. The local/test explicit schemas include matching tables; production
migration/backfill acceptance remains separate from H2 tests.

`V10__vault_insight_provenance.sql` adds nullable saved-insight time and source
revision fields. Existing insights remain readable with unknown provenance;
no date or source revision is invented for them. Current generation saves only
against the unchanged reflection revision and records its save time. Reflection
content/context edits clear the insight and its metadata together. Local/test
schemas include the same columns. Applying this forward migration and concurrent
acceptance on PostgreSQL remain separate from local H2 checks.

`V11__merch_checkout_idempotency.sql` adds a nullable checkout UUID and an
owner-scoped unique index, plus the original hosted currency and return URLs.
Native checkout forms keep their identity in the page URL and reuse one order
and reservation on retry or browser Back. Existing orders and legacy requests without a key retain their prior
behaviour. Hosted requests use the order ID as their provider idempotency key
and saved item snapshots as their line item. Unknown hosted results keep stock
reserved for reconciliation. Apply and verify this migration separately on
staging PostgreSQL; local H2 checks do not prove that deployment acceptance.

`V12__workout_feedback_sharing.sql` adds a non-null `feedback_shared` flag.
Apply it before the updated web application reads assignments. Old assignments
and new inserts from earlier versions default to private feedback. Check this
on a restored copy before release. If the application is rolled back, keep the
additive column and its values. Do not drop the column to reverse the release.

`V13__platform_checkout_attempts.sql` reserves a single outstanding hosted
Premium checkout per member. The table begins empty. It stores the plan,
amount in pence, attempt key, creation time, exact application return URLs
and optional provider session ID. It contains no payment card data.

Before deployment, pause new hosted checkouts on the old version and reconcile
its open sessions. Drain old instances before reopening checkout. Run Flyway
in the intended application schema. Verify the member foreign key, unique
session ID and plan constraints. A release rollback must leave the table
intact. Keep hosted checkout closed on an older build until all outstanding
attempts have been reconciled. An old application cannot enforce this guard.

For an uncertain payment, use the authorised provider dashboard to match the
attempt metadata, account, session, plan, amount and subscription. A null
session ID can mean that the provider response was lost. Never remove an
attempt solely because it is old. Recover a confirmed payment through the
verified callback or a retry of the recorded session. Escalate unresolved
results to the payment owner. Do not retry under a new key, alter entitlement
by hand or include provider response bodies in support notes.
