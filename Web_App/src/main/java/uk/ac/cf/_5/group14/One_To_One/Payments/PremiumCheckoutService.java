package uk.ac.cf._5.group14.One_To_One.Payments;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformPlan;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformSubscription;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformSubscriptionRepository;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformSubscriptionService;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformSubscriptionStatus;
import uk.ac.cf._5.group14.One_To_One.Users.User;
import uk.ac.cf._5.group14.One_To_One.Users.UserRepository;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;

@Service
public class PremiumCheckoutService {
    // Stripe v1 can discard an idempotency key after 24 hours. An unknown outcome
    // must be reconciled manually once it is too old for a safe retry.
    private static final Duration SAFE_RETRY = Duration.ofHours(23);

    private final PaymentProviderService provider;
    private final UserRepository users;
    private final PlatformSubscriptionRepository subscriptions;
    private final PlatformSubscriptionService billing;
    private final EntityManager entities;
    private final TransactionTemplate transaction;
    private final Clock clock;

    public PremiumCheckoutService(PaymentProviderService provider, UserRepository users,
                                  PlatformSubscriptionRepository subscriptions, PlatformSubscriptionService billing,
                                  EntityManager entities, PlatformTransactionManager manager, Clock clock) {
        this.provider = provider;
        this.users = users;
        this.subscriptions = subscriptions;
        this.billing = billing;
        this.entities = entities;
        this.transaction = new TransactionTemplate(manager);
        this.clock = clock;
    }

    public static final class ConfirmationPending extends IllegalStateException {
        private ConfirmationPending() {
            super("A previous checkout needs confirmation.");
        }
    }

    private record Reservation(PlatformCheckoutAttempt attempt, boolean fresh) {}

    /** Commit the reservation before any outbound request. Never wait on Stripe while holding a row lock. */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public PaymentCheckoutSession start(User user, PlatformPlan plan, String successUrl, String cancelUrl) {
        if (user == null || user.getId() == null || (plan != PlatformPlan.MONTHLY && plan != PlatformPlan.YEARLY)) {
            throw new IllegalArgumentException("A member and a recurring plan are required.");
        }
        Long userId = user.getId();
        Reservation reservation = reserve(userId, plan, successUrl, cancelUrl, null);
        PlatformCheckoutAttempt attempt = reservation.attempt();
        if (attempt.sessionId == null) {
            if (attempt.plan != plan || !samePrice(attempt)
                    || !clock.instant().isBefore(attempt.createdAt.plus(SAFE_RETRY))) {
                throw new ConfirmationPending();
            }
            PaymentCheckoutSession session = create(user, attempt);
            if (reservation.fresh()) return session;
            // A replay may have returned the original response for a now-closed session.
            attempt.sessionId = session.reference();
        }

        CheckoutSessionState state = provider.inspectCheckout(attempt.sessionId, userId,
                attempt.plan, UUID.fromString(attempt.key));
        switch (state.status()) {
            case COMPLETE -> {
                // Handle a lost browser return or delayed webhook. A completed session alone
                // is not payment evidence. Verify the provider's current subscription first.
                PaymentSubscriptionVerification paid = provider.verifyCheckoutSession(attempt.sessionId);
                if (paid == null || !paid.belongsTo(userId, attempt.plan) || !attempt.key.equals(paid.attemptId())
                        || !paid.matchesSubscription(activate(attempt.sessionId, paid))) {
                    throw new ConfirmationPending();
                }
                return new PaymentCheckoutSession(provider.providerName(), attempt.sessionId, null, true);
            }
            case OPEN -> {
                if (attempt.plan == plan && samePrice(attempt)) {
                    confirmBinding(attempt, attempt.sessionId);
                    return new PaymentCheckoutSession(provider.providerName(), attempt.sessionId, state.checkoutUrl());
                }
                // The member submitted different terms. A failed expiry, including a
                // concurrent payment, leaves the old reservation intact.
                provider.expireCheckout(attempt.sessionId);
            }
            case EXPIRED -> { /* The provider has ruled out a future payment on this session. */ }
        }
        return create(user, reserve(userId, plan, successUrl, cancelUrl, attempt).attempt());
    }

    private static boolean samePrice(PlatformCheckoutAttempt attempt) {
        return attempt.unitAmount == CheckoutPlanInfo.forPlan(attempt.plan).getUnitAmount();
    }

    private Reservation reserve(Long userId, PlatformPlan plan, String successUrl, String cancelUrl,
                                PlatformCheckoutAttempt retired) {
        return transaction.execute(status -> {
            requireEligible(userId);
            PlatformCheckoutAttempt current = entities.find(PlatformCheckoutAttempt.class, userId);
            if (retired != null && (current == null || !current.key.equals(retired.key)
                    || !retired.sessionId.equals(current.sessionId))) {
                throw new ConfirmationPending();
            }
            boolean fresh = current == null || retired != null;
            if (current == null) {
                current = new PlatformCheckoutAttempt(userId);
                current.reserve(plan, successUrl, cancelUrl, clock.instant());
                entities.persist(current);
            } else if (retired != null) {
                current.reserve(plan, successUrl, cancelUrl, clock.instant());
            }
            entities.flush();
            entities.detach(current);
            return new Reservation(current, fresh);
        });
    }

    private PaymentCheckoutSession create(User user, PlatformCheckoutAttempt reserved) {
        // The exact plan and return URLs must be identical even across host/configuration changes.
        PaymentCheckoutSession session = provider.createCheckoutSession(user, reserved.plan,
                reserved.successUrl, reserved.cancelUrl, UUID.fromString(reserved.key));
        confirmBinding(reserved, session.reference());
        return session;
    }

    private void confirmBinding(PlatformCheckoutAttempt reserved, String sessionId) {
        transaction.executeWithoutResult(status -> {
            requireEligible(reserved.userId);
            PlatformCheckoutAttempt current = entities.find(PlatformCheckoutAttempt.class, reserved.userId);
            if (current == null || !reserved.key.equals(current.key)
                    || (current.sessionId != null && !current.sessionId.equals(sessionId))) {
                throw new ConfirmationPending();
            }
            current.sessionId = sessionId;
            entities.flush();
            entities.detach(current);
        });
    }

    private void requireEligible(Long userId) {
        PlatformSubscription current = lockAccount(userId);
        if (current != null && !current.canStartCheckout(clock.instant())) {
            throw new ConfirmationPending();
        }
    }

    private PlatformSubscription lockAccount(Long userId) {
        // A member row always exists, including before the very first subscription.
        users.findByIdForUpdate(userId).orElseThrow(() -> new IllegalStateException("Member unavailable."));
        PlatformSubscription current = subscriptions.findForActivationByUserId(userId).orElse(null);
        // The pricing controller may have read this row before a concurrent webhook committed.
        if (current != null) entities.refresh(current);
        return current;
    }

    /** Browser return and signed webhook share the same atomic transition. */
    public PlatformSubscription activate(String sessionId, PaymentSubscriptionVerification verified) {
        return transaction.execute(status -> activateLocked(sessionId, verified));
    }

    private PlatformSubscription activateLocked(String sessionId, PaymentSubscriptionVerification verified) {
        if (sessionId == null || sessionId.isBlank() || verified == null
                || !verified.belongsTo(verified.userId(), verified.plan()) || verified.subscriptionId() == null) {
            throw new IllegalStateException("Incomplete checkout verification.");
        }
        PlatformSubscription current = lockAccount(verified.userId());
        if (current != null && verified.subscriptionId().equals(current.getProviderSubId())) {
            return current;
        }
        PlatformCheckoutAttempt attempt = entities.find(PlatformCheckoutAttempt.class, verified.userId());
        if (attempt == null) {
            // Legacy sessions issued before V13 have no attempt key. A tracked session without
            // its reservation has already been superseded and must never reactivate an old plan.
            if (verified.attemptId() != null) throw new ConfirmationPending();
        } else if (!attempt.key.equals(verified.attemptId()) || attempt.plan != verified.plan()
                || (attempt.sessionId != null && !attempt.sessionId.equals(sessionId))) {
            throw new ConfirmationPending();
        }
        PlatformSubscription activated = billing.activateSubscription(verified.userId(), verified.plan(),
                verified.customerId(), verified.subscriptionId(), verified.currentPeriodEnd());
        if (verified.matchesSubscription(activated)) {
            if (verified.cancelAtPeriodEnd()) {
                activated.setCancelAtPeriodEnd(true);
                activated.setStatus(PlatformSubscriptionStatus.EXPIRES);
            }
            if (attempt != null) entities.remove(attempt);
        }
        return activated;
    }
}
