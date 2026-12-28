package uk.ac.cf._5.group14.One_To_One.Payments;

import java.time.Instant;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformPlan;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformSubscription;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformSubscriptionStatus;

public record PaymentSubscriptionVerification(boolean active,
                                              String provider,
                                              String customerId,
                                              String subscriptionId,
                                              Instant currentPeriodEnd,
                                              String message,
                                              Long userId,
                                              PlatformPlan plan,
                                              String attemptId,
                                              boolean cancelAtPeriodEnd) {
    public PaymentSubscriptionVerification(boolean active, String provider, String customerId,
                                           String subscriptionId, Instant currentPeriodEnd, String message,
                                           Long userId, PlatformPlan plan, String attemptId) {
        this(active, provider, customerId, subscriptionId, currentPeriodEnd, message, userId, plan, attemptId, false);
    }

    public PaymentSubscriptionVerification(boolean active, String provider, String customerId,
                                           String subscriptionId, Instant currentPeriodEnd, String message,
                                           Long userId, PlatformPlan plan) {
        this(active, provider, customerId, subscriptionId, currentPeriodEnd, message, userId, plan, null);
    }

    public PaymentSubscriptionVerification(boolean active, String provider, String customerId,
                                           String subscriptionId, Instant currentPeriodEnd, String message) {
        this(active, provider, customerId, subscriptionId, currentPeriodEnd, message, null, null);
    }

    public boolean belongsTo(Long expectedUserId, PlatformPlan expectedPlan) {
        return active && expectedUserId != null && expectedUserId.equals(userId)
                && plan == expectedPlan && (plan == PlatformPlan.MONTHLY || plan == PlatformPlan.YEARLY);
    }

    public boolean matchesSubscription(PlatformSubscription subscription) {
        return subscription != null && belongsTo(subscription.getUserId(), subscription.getPlan())
                && subscriptionId != null && subscriptionId.equals(subscription.getProviderSubId())
                && customerId != null && customerId.equals(subscription.getProviderCustomerId())
                && !subscription.isCheckoutAllowed()
                && subscription.getStatus() != PlatformSubscriptionStatus.PAST_DUE;
    }
}
