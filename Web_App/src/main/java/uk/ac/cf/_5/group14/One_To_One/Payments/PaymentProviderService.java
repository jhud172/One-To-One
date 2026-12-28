package uk.ac.cf._5.group14.One_To_One.Payments;

import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformPlan;
import uk.ac.cf._5.group14.One_To_One.Users.User;

import java.util.UUID;

public interface PaymentProviderService {

    boolean isConfigured();

    boolean isSimulationMode();

    String providerName();

    PaymentCheckoutSession createCheckoutSession(User user, PlatformPlan plan, String successUrl, String cancelUrl, UUID attemptId);

    CheckoutSessionState inspectCheckout(String sessionId, Long userId, PlatformPlan plan, UUID attemptId);

    void expireCheckout(String sessionId);

    PaymentSubscriptionVerification verifyCheckoutSession(String sessionId);

    PaymentSubscriptionState currentSubscriptionState(String subscriptionId, String customerId);

    PaymentSubscriptionUpdate updateSubscriptionCancellation(String subscriptionId, boolean cancelAtPeriodEnd);
}
