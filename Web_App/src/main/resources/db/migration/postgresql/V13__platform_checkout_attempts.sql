-- Only pending hosted Premium checkouts. Do not infer attempts from existing subscriptions.
CREATE TABLE platform_checkout_attempts
(
    user_id       BIGINT PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    attempt_key   VARCHAR(36) NOT NULL UNIQUE,
    plan          VARCHAR(20) NOT NULL CHECK (plan IN ('MONTHLY', 'YEARLY')),
    unit_amount   BIGINT NOT NULL CHECK (unit_amount > 0),
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    success_url   VARCHAR(2048) NOT NULL,
    cancel_url    VARCHAR(2048) NOT NULL,
    session_id    VARCHAR(255) UNIQUE
);
