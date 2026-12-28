package uk.ac.cf._5.group14.One_To_One.Payments;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformPlan;

import java.time.Instant;
import java.util.UUID;

/** One outstanding hosted checkout per member. No card data or hosted payment URL is stored. */
@Entity
@Table(name = "platform_checkout_attempts")
class PlatformCheckoutAttempt {
    @Id
    @Column(name = "user_id")
    Long userId;

    @Column(name = "attempt_key", nullable = false, length = 36, unique = true)
    String key;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    PlatformPlan plan;

    @Column(name = "unit_amount", nullable = false)
    long unitAmount;

    @Column(name = "created_at", nullable = false)
    Instant createdAt;

    @Column(name = "success_url", nullable = false, length = 2048)
    String successUrl;

    @Column(name = "cancel_url", nullable = false, length = 2048)
    String cancelUrl;

    @Column(name = "session_id", unique = true)
    String sessionId;

    protected PlatformCheckoutAttempt() {}

    PlatformCheckoutAttempt(Long userId) {
        this.userId = userId;
    }

    void reserve(PlatformPlan plan, String successUrl, String cancelUrl, Instant now) {
        this.key = UUID.randomUUID().toString();
        this.plan = plan;
        this.unitAmount = CheckoutPlanInfo.forPlan(plan).getUnitAmount();
        this.createdAt = now;
        this.successUrl = successUrl;
        this.cancelUrl = cancelUrl;
        this.sessionId = null;
    }
}
