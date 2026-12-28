package uk.ac.cf._5.group14.One_To_One.Payments;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.FormBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformPlan;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformSubscriptionStatus;
import uk.ac.cf._5.group14.One_To_One.Users.User;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.UUID;

@Service
public class StripePaymentProviderService implements PaymentProviderService {

    private static final Logger log = LoggerFactory.getLogger(StripePaymentProviderService.class);
    private static final String STRIPE_API_BASE = "https://api.stripe.com/v1";

    private final OkHttpClient client = new OkHttpClient.Builder().followRedirects(false).build();
    private final ObjectMapper mapper = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    @Value("${app.payments.stripe.secret-key:}")
    private String secretKey;

    @Value("${app.payments.stripe.webhook-secret:}")
    private String webhookSecret;

    @Value("${app.payments.currency:gbp}")
    private String currency = "gbp";

    @Value("${app.payments.stripe.allow-simulation:false}")
    private boolean simulationAllowed;

    @Autowired
    private Environment environment;

    @Override
    public boolean isConfigured() {
        // Renewal, failed payments and cancellation all rely on signed provider events.
        return "gbp".equalsIgnoreCase(currency)
                && (isSimulationMode() || (hasHostedKey() && StripeWebhookService.hasSigningSecret(webhookSecret)));
    }

    @Override
    public boolean isSimulationMode() {
        if (!simulationAllowed || !"false".equals(normalizedSecretKey()) || environment == null) return false;
        String[] profiles = environment.getActiveProfiles();
        if (profiles.length == 0) return false;
        for (String profile : profiles) {
            if (!"local".equals(profile) && !"test".equals(profile)) return false;
        }
        return !environment.containsProperty("RENDER") && !environment.containsProperty("RENDER_INSTANCE_ID")
                && !environment.containsProperty("RENDER_SERVICE_ID") && !environment.containsProperty("RENDER_EXTERNAL_URL")
                && !environment.containsProperty("RENDER_EXTERNAL_HOSTNAME");
    }

    @Override
    public String providerName() {
        return isSimulationMode() ? "Simulated checkout" : "Stripe";
    }

    @Override
    public PaymentCheckoutSession createCheckoutSession(User user, PlatformPlan plan, String successUrl,
                                                       String cancelUrl, UUID attemptId) {
        if (!isConfigured() || isSimulationMode()) {
            throw new IllegalStateException("Secure subscription checkout is not configured yet.");
        }
        requireAttempt(user == null ? null : user.getId(), plan, attemptId);

        FormBody.Builder form = new FormBody.Builder()
                .add("mode", "subscription")
                .add("success_url", successUrl)
                .add("cancel_url", cancelUrl)
                .add("client_reference_id", String.valueOf(user.getId()))
                .add("metadata[scope]", "platform_premium")
                .add("metadata[userId]", String.valueOf(user.getId()))
                .add("metadata[plan]", plan.name())
                .add("metadata[attemptId]", attemptId.toString())
                .add("subscription_data[metadata][scope]", "platform_premium")
                .add("subscription_data[metadata][userId]", String.valueOf(user.getId()))
                .add("subscription_data[metadata][plan]", plan.name())
                .add("subscription_data[metadata][attemptId]", attemptId.toString())
                .add("line_items[0][quantity]", "1")
                .add("line_items[0][price_data][currency]", "gbp")
                .add("line_items[0][price_data][product_data][name]", productName(plan))
                .add("line_items[0][price_data][recurring][interval]", recurringInterval(plan))
                .add("line_items[0][price_data][unit_amount]", String.valueOf(CheckoutPlanInfo.forPlan(plan).getUnitAmount()));

        Request request = new Request.Builder()
                .url(STRIPE_API_BASE + "/checkout/sessions")
                .post(form.build())
                .addHeader("Idempotency-Key", "premium-" + attemptId)
                .addHeader("Authorization", "Bearer " + normalizedSecretKey())
                .build();

        JsonNode session = checkoutResponse(request);
        String sessionId = session.path("id").textValue();
        if (!validSessionId(sessionId) || !"open".equals(session.path("status").textValue())) {
            throw new IllegalStateException("The provider did not return an open checkout session.");
        }
        requireBinding(session, user.getId(), plan, attemptId);
        return new PaymentCheckoutSession(providerName(), sessionId, hostedCheckoutUrl(session));
    }

    @Override
    public CheckoutSessionState inspectCheckout(String sessionId, Long userId, PlatformPlan plan, UUID attemptId) {
        requireAttempt(userId, plan, attemptId);
        JsonNode session = checkoutResponse(sessionRequest(sessionId, "").get().build());
        if (!sessionId.equals(session.path("id").textValue())) {
            throw new IllegalStateException("The provider returned a different checkout session.");
        }
        requireBinding(session, userId, plan, attemptId);
        return switch (session.path("status").asText("")) {
            case "open" -> new CheckoutSessionState(CheckoutSessionState.Status.OPEN, hostedCheckoutUrl(session));
            case "complete" -> new CheckoutSessionState(CheckoutSessionState.Status.COMPLETE, null);
            case "expired" -> new CheckoutSessionState(CheckoutSessionState.Status.EXPIRED, null);
            default -> throw new IllegalStateException("The checkout session status is unknown.");
        };
    }

    @Override
    public void expireCheckout(String sessionId) {
        Request request = sessionRequest(sessionId, "/expire").post(new FormBody.Builder().build()).build();
        JsonNode session = checkoutResponse(request);
        if (!sessionId.equals(session.path("id").textValue()) || !"expired".equals(session.path("status").textValue())) {
            throw new IllegalStateException("The provider did not confirm checkout expiry.");
        }
    }

    private Request.Builder sessionRequest(String sessionId, String suffix) {
        ensureConfigured();
        if (isSimulationMode()) {
            throw new IllegalStateException("Hosted checkout is unavailable during simulation.");
        }
        if (!validSessionId(sessionId)) {
            throw new IllegalArgumentException("Invalid checkout session.");
        }
        return new Request.Builder()
                .url(STRIPE_API_BASE + "/checkout/sessions/" + sessionId + suffix)
                .addHeader("Authorization", "Bearer " + normalizedSecretKey());
    }

    private JsonNode checkoutResponse(Request request) {
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                log.warn("Stripe checkout request failed with status {}", response.code());
                throw new IllegalStateException("The provider could not confirm the checkout.");
            }
            JsonNode result = mapper.readTree(response.body().byteStream());
            if (result == null || !result.isObject()) {
                throw new IllegalStateException("Invalid checkout response.");
            }
            return result;
        } catch (IOException failure) {
            // HTTP and JSON exception messages can contain session URLs or provider payloads.
            log.warn("Stripe checkout request failed ({})", failure.getClass().getSimpleName());
            throw new IllegalStateException("The provider could not confirm the checkout.");
        }
    }

    private static void requireAttempt(Long userId, PlatformPlan plan, UUID attemptId) {
        if (userId == null || userId <= 0 || attemptId == null
                || (plan != PlatformPlan.MONTHLY && plan != PlatformPlan.YEARLY)) {
            throw new IllegalArgumentException("A member, recurring plan and payment attempt are required.");
        }
    }

    private static boolean validSessionId(String id) {
        return id != null && id.matches("cs_[A-Za-z0-9_]+");
    }

    private static void requireBinding(JsonNode session, Long userId, PlatformPlan plan, UUID attemptId) {
        JsonNode metadata = session.path("metadata");
        if (!"subscription".equals(session.path("mode").textValue())
                || !userId.toString().equals(session.path("client_reference_id").textValue())
                || !"platform_premium".equals(metadata.path("scope").textValue())
                || !userId.toString().equals(metadata.path("userId").textValue())
                || !plan.name().equals(metadata.path("plan").textValue())
                || !attemptId.toString().equals(metadata.path("attemptId").textValue())) {
            throw new IllegalStateException("The checkout session does not match this payment attempt.");
        }
    }

    private static String hostedCheckoutUrl(JsonNode session) {
        String url = session.path("url").textValue();
        if (url != null) {
            try {
                URI uri = URI.create(url);
                if ("https".equalsIgnoreCase(uri.getScheme()) && "checkout.stripe.com".equalsIgnoreCase(uri.getHost())
                        && uri.getRawUserInfo() == null && (uri.getPort() == -1 || uri.getPort() == 443)
                        && uri.getRawPath().length() > 1) {
                    return url;
                }
            } catch (IllegalArgumentException malformed) {
                // Do not propagate an untrusted URL in an exception or a redirect.
            }
        }
        throw new IllegalStateException("The provider did not return a trusted checkout link.");
    }

    @Override
    public PaymentSubscriptionVerification verifyCheckoutSession(String sessionId) {
        ensureConfigured();
        if (isSimulationMode() || !validSessionId(sessionId)) {
            return new PaymentSubscriptionVerification(false, providerName(), null, null, null, "Missing checkout session.");
        }

        try {
            JsonNode session = checkoutResponse(sessionRequest(sessionId, "").get().build());
            String status = session.path("status").asText("");
            String customerId = session.path("customer").asText("");
            String subscriptionId = session.path("subscription").asText("");
            if (!sessionId.equals(session.path("id").textValue())
                    || !"complete".equals(status) || !"paid".equals(session.path("payment_status").asText())
                    || !"subscription".equals(session.path("mode").asText())
                    || !customerId.matches("cus_[A-Za-z0-9_]+") || !validSubscriptionId(subscriptionId)) {
                return new PaymentSubscriptionVerification(false, providerName(), customerId, subscriptionId, null, "Subscription checkout was not completed.");
            }

            JsonNode metadata = session.path("metadata");
            Long userId = Long.valueOf(metadata.path("userId").asText(""));
            PlatformPlan plan = PlatformPlan.valueOf(metadata.path("plan").asText(""));
            // Legacy sessions have no attempt field. A damaged field must never take that path.
            String attemptId = metadata.path("attemptId").textValue();
            if (!"platform_premium".equals(metadata.path("scope").asText()) || userId <= 0
                    || !userId.toString().equals(metadata.path("userId").textValue())
                    || !userId.toString().equals(session.path("client_reference_id").textValue())
                    || (metadata.has("attemptId") && (attemptId == null || !UUID.fromString(attemptId).toString().equals(attemptId)))
                    || (plan != PlatformPlan.MONTHLY && plan != PlatformPlan.YEARLY)) {
                return new PaymentSubscriptionVerification(false, providerName(), null, null, null, "Subscription checkout details could not be verified.");
            }
            JsonNode subscription = fetchSubscription(subscriptionId);
            Instant currentPeriodEnd = StripeSubscriptionPayload.periodEnd(subscription);
            if (!matchesPaidPlan(subscription, subscriptionId, customerId, userId, plan, attemptId)
                    || currentPeriodEnd == null || !currentPeriodEnd.isAfter(Instant.now())) {
                return new PaymentSubscriptionVerification(false, providerName(), null, null, null, "Subscription details are unavailable. Please try again.");
            }
            return new PaymentSubscriptionVerification(true, providerName(), customerId, subscriptionId, currentPeriodEnd,
                    "Subscription activated.", userId, plan, attemptId, subscription.path("cancel_at_period_end").booleanValue());
        } catch (IllegalArgumentException | IllegalStateException e) {
            log.warn("Stripe pricing checkout verification failed ({})", e.getClass().getSimpleName());
            return new PaymentSubscriptionVerification(false, providerName(), null, null, null, "Subscription checkout could not be verified.");
        }
    }

    @Override
    public PaymentSubscriptionUpdate updateSubscriptionCancellation(String subscriptionId, boolean cancelAtPeriodEnd) {
        ensureConfigured();
        if (subscriptionId == null || subscriptionId.isBlank()) {
            return new PaymentSubscriptionUpdate(false, cancelAtPeriodEnd, null, "Missing subscription id.");
        }
        if (isSimulationMode() && subscriptionId.startsWith("sim-")) {
            return new PaymentSubscriptionUpdate(
                    true,
                    cancelAtPeriodEnd,
                    null,
                    "Simulated subscription updated.");
        }
        if (isSimulationMode() || !validSubscriptionId(subscriptionId)) {
            return new PaymentSubscriptionUpdate(false, cancelAtPeriodEnd, null,
                    "The subscription does not match the payment provider.");
        }

        Request request = new Request.Builder()
                .url(STRIPE_API_BASE + "/subscriptions/" + subscriptionId.trim())
                .post(new FormBody.Builder()
                        .add("cancel_at_period_end", String.valueOf(cancelAtPeriodEnd))
                        .build())
                .addHeader("Authorization", "Bearer " + normalizedSecretKey())
                .build();

        try (Response response = client.newCall(request).execute()) {
            String body = response.body() != null ? response.body().string() : "{}";
            if (!response.isSuccessful()) {
                log.warn("Stripe subscription cancellation update failed with status {}", response.code());
                return new PaymentSubscriptionUpdate(
                        false,
                        cancelAtPeriodEnd,
                        null,
                        "Subscription could not be updated with Stripe.");
            }

            JsonNode subscription = mapper.readTree(body);
            if (subscription == null || !subscriptionId.equals(subscription.path("id").textValue())
                    || !subscription.path("cancel_at_period_end").isBoolean()
                    || subscription.path("cancel_at_period_end").booleanValue() != cancelAtPeriodEnd) {
                return new PaymentSubscriptionUpdate(false, cancelAtPeriodEnd, null,
                        "The payment provider could not confirm the requested change.");
            }
            boolean providerCancelAtPeriodEnd = subscription.path("cancel_at_period_end").booleanValue();
            Instant periodEnd = StripeSubscriptionPayload.periodEnd(subscription);
            return new PaymentSubscriptionUpdate(
                    true,
                    providerCancelAtPeriodEnd,
                    periodEnd,
                    providerCancelAtPeriodEnd
                            ? "Subscription will cancel at the end of the billing period."
                            : "Subscription cancellation was reversed.");
        } catch (IOException e) {
            log.warn("Stripe subscription cancellation update failed ({})", e.getClass().getSimpleName());
            return new PaymentSubscriptionUpdate(
                    false,
                    cancelAtPeriodEnd,
                    null,
                    "Subscription could not be updated with Stripe.");
        }
    }

    private static boolean validSubscriptionId(String id) {
        return id != null && id.matches("sub_[A-Za-z0-9_]+");
    }

    @Override
    public PaymentSubscriptionState currentSubscriptionState(String subscriptionId, String customerId) {
        if (!hasHostedKey() || !validSubscriptionId(subscriptionId) || customerId == null || customerId.isBlank()) {
            throw new IllegalStateException("Missing hosted subscription binding.");
        }
        JsonNode subscription = fetchSubscription(subscriptionId);
        if (!subscriptionId.equals(subscription.path("id").textValue())
                || !customerId.equals(subscription.path("customer").textValue())) {
            throw new IllegalStateException("The provider returned an unrelated subscription.");
        }
        Instant end = StripeSubscriptionPayload.periodEnd(subscription);
        PlatformSubscriptionStatus status = switch (subscription.path("status").asText("")) {
            case "active", "trialing" -> {
                if (!subscription.path("cancel_at_period_end").isBoolean() || end == null || !end.isAfter(Instant.now())) {
                    throw new IllegalStateException("Incomplete subscription period.");
                }
                yield subscription.path("cancel_at_period_end").booleanValue()
                        ? PlatformSubscriptionStatus.EXPIRES : PlatformSubscriptionStatus.ACTIVE;
            }
            case "canceled", "incomplete_expired" -> PlatformSubscriptionStatus.CANCELLED;
            case "past_due", "incomplete", "paused", "unpaid" -> PlatformSubscriptionStatus.PAST_DUE;
            default -> throw new IllegalStateException("Unknown subscription status.");
        };
        return new PaymentSubscriptionState(status, end);
    }

    private JsonNode fetchSubscription(String subscriptionId) {
        Request request = new Request.Builder()
                .url(STRIPE_API_BASE + "/subscriptions/" + subscriptionId)
                .get()
                .addHeader("Authorization", "Bearer " + normalizedSecretKey())
                .build();

        return checkoutResponse(request);
    }

    private boolean matchesPaidPlan(JsonNode subscription, String subscriptionId, String customerId, Long userId,
                                    PlatformPlan plan, String attemptId) {
        JsonNode metadata = subscription.path("metadata");
        if (!subscriptionId.equals(subscription.path("id").textValue())
                || !customerId.equals(subscription.path("customer").textValue())
                || !"active".equals(subscription.path("status").textValue())
                || !subscription.path("cancel_at_period_end").isBoolean()
                || !"gbp".equals(subscription.path("currency").textValue())
                || !"platform_premium".equals(metadata.path("scope").textValue())
                || !userId.toString().equals(metadata.path("userId").textValue())
                || !plan.name().equals(metadata.path("plan").textValue())
                || (attemptId == null ? metadata.has("attemptId") : !attemptId.equals(metadata.path("attemptId").textValue()))) {
            return false;
        }

        JsonNode items = subscription.path("items");
        JsonNode lines = items.path("data");
        if (!lines.isArray() || lines.size() != 1 || items.path("has_more").asBoolean(false)) return false;
        JsonNode line = lines.get(0);
        JsonNode price = line.path("price");
        JsonNode recurring = price.path("recurring");
        JsonNode end = line.has("current_period_end") ? line.path("current_period_end") : subscription.path("current_period_end");
        return exactNumber(line.path("quantity"), 1)
                && "gbp".equals(price.path("currency").textValue())
                && exactNumber(price.path("unit_amount"), CheckoutPlanInfo.forPlan(plan).getUnitAmount())
                && recurringInterval(plan).equals(recurring.path("interval").textValue())
                && exactNumber(recurring.path("interval_count"), 1)
                && end.isIntegralNumber() && end.canConvertToLong() && end.longValue() > 0
                && (!subscription.has("current_period_end") || exactNumber(subscription.path("current_period_end"), end.longValue()));
    }

    private static boolean exactNumber(JsonNode value, long expected) {
        return value.isIntegralNumber() && value.canConvertToLong() && value.longValue() == expected;
    }

    private String productName(PlatformPlan plan) {
        return switch (plan) {
            case MONTHLY -> "Platform Premium Monthly";
            case YEARLY -> "Platform Premium Yearly";
            case INFINITE -> "Platform Premium";
        };
    }

    private String recurringInterval(PlatformPlan plan) {
        return plan == PlatformPlan.YEARLY ? "year" : "month";
    }

    private void ensureConfigured() {
        // Existing payments and cancellation requests remain manageable if pricing is unavailable.
        if (!hasHostedKey() && !isSimulationMode()) {
            throw new IllegalStateException("Secure subscription checkout is not configured yet.");
        }
    }

    private String normalizedSecretKey() {
        return secretKey == null ? "" : secretKey.trim();
    }

    private boolean hasHostedKey() {
        String key = normalizedSecretKey();
        return !key.isBlank() && !"false".equalsIgnoreCase(key);
    }
}
