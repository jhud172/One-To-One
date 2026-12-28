package uk.ac.cf._5.group14.One_To_One.PaymentsTests;

import okhttp3.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;
import uk.ac.cf._5.group14.One_To_One.Payments.CheckoutSessionState;
import uk.ac.cf._5.group14.One_To_One.Payments.StripePaymentProviderService;
import uk.ac.cf._5.group14.One_To_One.Payments.CheckoutPlanInfo;
import uk.ac.cf._5.group14.One_To_One.Users.User;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformPlan;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformSubscriptionStatus;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StripeCheckoutVerificationTest {
    private static final UUID ATTEMPT = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final String SESSION_ID = "cs_test_fixture";
    private static final String CHECKOUT_URL = "https://checkout.stripe.com/c/pay/cs_test_fixture#hosted";
    private static final String OPEN = """
            {"id":"%s","mode":"subscription","status":"open","url":"%s","client_reference_id":"5",
             "metadata":{"scope":"platform_premium","userId":"5","plan":"MONTHLY","attemptId":"%s"}}
            """.formatted(SESSION_ID, CHECKOUT_URL, ATTEMPT);

    private StripePaymentProviderService intercepted(Interceptor interceptor) {
        var provider = new StripePaymentProviderService();
        ReflectionTestUtils.setField(provider, "secretKey", "local-checkout-fixture");
        ReflectionTestUtils.setField(provider, "webhookSecret", "signing-fixture");
        var client = new OkHttpClient.Builder().addInterceptor(interceptor).build();
        ReflectionTestUtils.setField(provider, "client", client);
        return provider;
    }

    private Response reply(Request request, int status, String body) {
        return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(status)
                .message("Local fixture").body(ResponseBody.create(body, MediaType.get("application/json"))).build();
    }

    private void create(StripePaymentProviderService provider, PlatformPlan plan) {
        var member = new User();
        member.setId(5L);
        var session = provider.createCheckoutSession(member, plan,
                "https://example.test/success", "https://example.test/cancel", ATTEMPT);
        assertThat(session.reference()).isEqualTo(SESSION_ID);
        assertThat(session.checkoutUrl()).isEqualTo(CHECKOUT_URL);
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"MONTHLY,12,1200,month", "YEARLY,108,10800,year"})
    void displayedPricesAndRetryKeysMatchHostedCheckout(PlatformPlan plan, String pounds, String pence, String period) {
        var provider = intercepted(chain -> {
            Request request = chain.request();
            assertThat(request.method()).isEqualTo("POST");
            assertThat(request.url().encodedPath()).isEqualTo("/v1/checkout/sessions");
            assertThat(request.header("Idempotency-Key")).isEqualTo("premium-" + ATTEMPT);
            FormBody body = (FormBody) request.body();
            var fields = new java.util.HashMap<String, String>();
            for (int i = 0; i < body.size(); ++i) fields.put(body.name(i), body.value(i));
            assertThat(fields).containsEntry("line_items[0][price_data][unit_amount]", pence)
                    .containsEntry("line_items[0][price_data][currency]", "gbp")
                    .containsEntry("metadata[userId]", "5")
                    .containsEntry("metadata[plan]", plan.name())
                    .containsEntry("metadata[attemptId]", ATTEMPT.toString())
                    .containsEntry("subscription_data[metadata][attemptId]", ATTEMPT.toString())
                    .containsEntry("line_items[0][price_data][recurring][interval]", period);
            return reply(request, 200, OPEN.replace("MONTHLY", plan.name()));
        });
        assertThat(CheckoutPlanInfo.forPlan(plan).getAmount()).isEqualTo(pounds);
        assertThat(CheckoutPlanInfo.YEARLY.getAnnualSaving()).isEqualTo("36");
        create(provider, plan);
        create(provider, plan);
    }

    @Test
    void cannotChargeAnotherCurrencyForSterlingPlans() {
        var provider = new StripePaymentProviderService();
        ReflectionTestUtils.setField(provider, "secretKey", "checkout-fixture");
        ReflectionTestUtils.setField(provider, "webhookSecret", "signing-fixture");
        ReflectionTestUtils.setField(provider, "currency", "usd");
        assertThat(provider.isConfigured()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"2bd", " 2BD ", "2bD", "FALSE", " "})
    void placeholderApiKeysNeverReachStripe(String missing) {
        var provider = intercepted(chain -> { throw new AssertionError("Unexpected network request"); });
        ReflectionTestUtils.setField(provider, "secretKey", missing);
        allowSimulation(provider, "test");
        assertThat(provider.isConfigured()).isFalse();
        assertThat(provider.isSimulationMode()).isFalse();
        assertThatThrownBy(() -> create(provider, PlatformPlan.MONTHLY)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> provider.inspectCheckout(SESSION_ID, 5L, PlatformPlan.MONTHLY, ATTEMPT))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> provider.expireCheckout(SESSION_ID)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> provider.verifyCheckoutSession(SESSION_ID)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> provider.updateSubscriptionCancellation("sub_test", true))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> provider.currentSubscriptionState("sub_test", "cus_test"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void placeholderSigningSecretStopsCreationButNotExistingSubscriptionChecks() {
        var provider = provider(SESSION);
        ReflectionTestUtils.setField(provider, "webhookSecret", " 2Bd ");
        assertThat(provider.isConfigured()).isFalse();
        assertThat(provider.verifyCheckoutSession(SESSION_ID).active()).isTrue();
        assertThat(provider.currentSubscriptionState("sub_test", "cus_test").status())
                .isEqualTo(PlatformSubscriptionStatus.ACTIVE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "False", " false ", "2bd", " 2BD "})
    void hostedCheckoutRequiresSignedUpdatesButLocalSimulationDoesNot(String missing) {
        var provider = new StripePaymentProviderService();
        ReflectionTestUtils.setField(provider, "secretKey", "checkout-fixture");
        ReflectionTestUtils.setField(provider, "webhookSecret", missing);
        assertThat(provider.isConfigured()).isFalse();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> provider.createCheckoutSession(
                new User(), PlatformPlan.MONTHLY, "https://example.test/success", "https://example.test/cancel", ATTEMPT))
                .isInstanceOf(IllegalStateException.class);
        ReflectionTestUtils.setField(provider, "secretKey", "false");
        assertThat(provider.isConfigured()).isFalse();
        allowSimulation(provider, "test");
        assertThat(provider.isConfigured()).isTrue();
        assertThat(provider.isSimulationMode()).isTrue();
    }

    private MockEnvironment allowSimulation(StripePaymentProviderService provider, String... profiles) {
        var environment = new MockEnvironment();
        environment.setActiveProfiles(profiles);
        ReflectionTestUtils.setField(provider, "environment", environment);
        ReflectionTestUtils.setField(provider, "simulationAllowed", true);
        return environment;
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "test"})
    void simulationNeedsBothAnAllowedProfileAndExplicitOptIn(String profile) {
        var provider = intercepted(chain -> { throw new AssertionError("Unexpected network request"); });
        ReflectionTestUtils.setField(provider, "secretKey", "false");
        allowSimulation(provider, profile);
        assertThat(provider.isConfigured()).isTrue();
        assertThat(provider.isSimulationMode()).isTrue();
        assertThat(provider.updateSubscriptionCancellation("sim-sub-5", true).successful()).isTrue();
        assertThat(provider.updateSubscriptionCancellation("sub_real", true).successful()).isFalse();
        assertThat(provider.verifyCheckoutSession(SESSION_ID).active()).isFalse();
        assertThatThrownBy(() -> create(provider, PlatformPlan.MONTHLY)).isInstanceOf(IllegalStateException.class);

        ReflectionTestUtils.setField(provider, "simulationAllowed", false);
        assertThat(provider.isSimulationMode()).isFalse();
        assertThat(provider.isConfigured()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"RENDER", "RENDER_INSTANCE_ID", "RENDER_SERVICE_ID", "RENDER_EXTERNAL_URL", "RENDER_EXTERNAL_HOSTNAME"})
    void renderCannotEnableSimulationWithLocalSettings(String marker) {
        var provider = intercepted(chain -> { throw new AssertionError("Unexpected network request"); });
        ReflectionTestUtils.setField(provider, "secretKey", "false");
        allowSimulation(provider, "local").setProperty(marker, "true");
        assertThat(provider.isSimulationMode()).isFalse();
        assertThat(provider.isConfigured()).isFalse();
    }

    @Test
    void hostedOrUnspecifiedProfilesCannotGrantDemoPremium() {
        var provider = intercepted(chain -> { throw new AssertionError("Unexpected network request"); });
        ReflectionTestUtils.setField(provider, "secretKey", "false");
        allowSimulation(provider);
        assertThat(provider.isConfigured()).isFalse();
        allowSimulation(provider, "render");
        assertThat(provider.isConfigured()).isFalse();
        allowSimulation(provider, "local", "render");
        assertThat(provider.isConfigured()).isFalse();
        allowSimulation(provider, "production");
        assertThat(provider.isConfigured()).isFalse();
    }

    @Test
    void hostedCancellationRejectsDemoIdsAndUnsafeProviderIds() {
        var provider = intercepted(chain -> { throw new AssertionError("Unexpected network request"); });
        assertThat(provider.updateSubscriptionCancellation("sim-sub-5", true).successful()).isFalse();
        assertThat(provider.updateSubscriptionCancellation("sub_wrong/path", false).successful()).isFalse();
    }

    private static final String SESSION = """
            {"id":"cs_test_fixture","status":"complete","payment_status":"paid","mode":"subscription",
             "customer":"cus_test","subscription":"sub_test","client_reference_id":"5",
             "metadata":{"scope":"platform_premium","userId":"5","plan":"MONTHLY"}}
            """;
    private static final String SUBSCRIPTION = """
            {"id":"sub_test","customer":"cus_test","status":"active","currency":"gbp","cancel_at_period_end":false,
             "metadata":{"scope":"platform_premium","userId":"5","plan":"MONTHLY"},
             "items":{"has_more":false,"data":[{"current_period_end":4102444800,"quantity":1,
              "price":{"currency":"gbp","unit_amount":1200,"recurring":{"interval":"month","interval_count":1}}}]}}
            """;

    private StripePaymentProviderService provider(String sessionBody) {
        return provider(sessionBody, SUBSCRIPTION);
    }

    private StripePaymentProviderService provider(String sessionBody, String subscriptionBody) {
        return intercepted(chain -> {
            String path = chain.request().url().encodedPath();
            if (path.startsWith("/v1/checkout/sessions/")) return reply(chain.request(), 200, sessionBody);
            assertThat(path).isEqualTo("/v1/subscriptions/sub_test");
            return reply(chain.request(), 200, subscriptionBody);
        });
    }

    @Test
    void subscriptionReadChecksProviderIdentityCustomerAndPeriod() {
        var current = provider(SESSION).currentSubscriptionState("sub_test", "cus_test");
        assertThat(current.status()).isEqualTo(PlatformSubscriptionStatus.ACTIVE);
        assertThat(current.periodEnd()).isEqualTo(java.time.Instant.ofEpochSecond(4102444800L));
        assertThatThrownBy(() -> provider(SESSION).currentSubscriptionState("sub_test", "cus_other"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> provider(SESSION, SUBSCRIPTION.replace("sub_test", "sub_other"))
                .currentSubscriptionState("sub_test", "cus_test")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> provider(SESSION, SUBSCRIPTION.replace("4102444800", "1"))
                .currentSubscriptionState("sub_test", "cus_test")).isInstanceOf(IllegalStateException.class);
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"past_due,PAST_DUE", "canceled,CANCELLED", "unpaid,PAST_DUE"})
    void subscriptionReadMapsProviderStatus(String status, PlatformSubscriptionStatus expected) {
        var current = provider(SESSION, SUBSCRIPTION.replace("active", status))
                .currentSubscriptionState("sub_test", "cus_test");
        assertThat(current.status()).isEqualTo(expected);
    }

    @Test
    void verifiedPaidSessionCarriesItsAuthoritativeOwnerAndPlan() {
        var result = provider(SESSION).verifyCheckoutSession("cs_test_fixture");
        assertThat(result.active()).isTrue();
        assertThat(result.attemptId()).isNull();
        assertThat(result.cancelAtPeriodEnd()).isFalse();
        assertThat(result.belongsTo(5L, PlatformPlan.MONTHLY)).isTrue();
        assertThat(result.belongsTo(6L, PlatformPlan.MONTHLY)).isFalse();
        assertThat(result.belongsTo(5L, PlatformPlan.YEARLY)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"unpaid", "other-scope", "wrong-reference", "missing-owner", "infinite-plan"})
    void rejectsUnpaidOrUnboundSession(String defect) {
        String body = switch (defect) {
            case "unpaid" -> SESSION.replace("\"paid\"", "\"unpaid\"");
            case "other-scope" -> SESSION.replace("platform_premium", "merch");
            case "wrong-reference" -> SESSION.replace("\"client_reference_id\":\"5\"", "\"client_reference_id\":\"99\"");
            case "missing-owner" -> SESSION.replace("\"userId\":\"5\"", "\"userId\":\"\"");
            default -> SESSION.replace("MONTHLY", "INFINITE");
        };
        assertThat(provider(body).verifyCheckoutSession("cs_test_fixture").active()).isFalse();
    }

    @Test
    void verifiedCheckoutCarriesItsAttemptAndRequiresRequestedSession() {
        String paid = withAttempt(SESSION);
        var result = provider(paid, withAttempt(SUBSCRIPTION)).verifyCheckoutSession(SESSION_ID);
        assertThat(result.active()).isTrue();
        assertThat(result.attemptId()).isEqualTo(ATTEMPT.toString());
        assertThat(provider(paid, withAttempt(SUBSCRIPTION)).verifyCheckoutSession("cs_other").active()).isFalse();
    }

    private String withAttempt(String body) {
        return body.replace("\"metadata\":{", "\"metadata\":{\"attemptId\":\"" + ATTEMPT + "\",");
    }

    @Test
    void yearlyCheckoutPreservesScheduledCancellationAndLegacyPeriodField() {
        String yearly = SUBSCRIPTION.replace("MONTHLY", "YEARLY").replace("1200", "10800")
                .replace("\"month\"", "\"year\"")
                .replace("\"current_period_end\":4102444800,", "")
                .replace("\"cancel_at_period_end\":false", "\"cancel_at_period_end\":true,\"current_period_end\":4102444800");
        var result = provider(withAttempt(SESSION.replace("MONTHLY", "YEARLY")), withAttempt(yearly))
                .verifyCheckoutSession(SESSION_ID);
        assertThat(result.active()).isTrue();
        assertThat(result.belongsTo(5L, PlatformPlan.YEARLY)).isTrue();
        assertThat(result.cancelAtPeriodEnd()).isTrue();
        assertThat(result.currentPeriodEnd()).isEqualTo(java.time.Instant.ofEpochSecond(4102444800L));
    }

    @Test
    void attemptMetadataMustAgreeOnBothObjects() {
        assertThat(provider(withAttempt(SESSION), SUBSCRIPTION).verifyCheckoutSession(SESSION_ID).active()).isFalse();
        assertThat(provider(SESSION, withAttempt(SUBSCRIPTION)).verifyCheckoutSession(SESSION_ID).active()).isFalse();
        String wrongAttempt = withAttempt(SUBSCRIPTION).replace(ATTEMPT.toString(), UUID.randomUUID().toString());
        assertThat(provider(withAttempt(SESSION), wrongAttempt).verifyCheckoutSession(SESSION_ID).active()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"id", "customer", "scope", "owner", "plan", "subscription currency", "line currency",
            "amount", "fractional", "interval", "interval count", "quantity", "pagination", "extra line",
            "cancelled", "overdue", "expired", "period conflict", "unknown renewal"})
    void rejectsUnexpectedSubscriptionTerms(String defect) {
        String broken = switch (defect) {
            case "id" -> SUBSCRIPTION.replace("sub_test", "sub_other");
            case "customer" -> SUBSCRIPTION.replace("cus_test", "cus_other");
            case "scope" -> SUBSCRIPTION.replace("platform_premium", "merch");
            case "owner" -> SUBSCRIPTION.replace("\"userId\":\"5\"", "\"userId\":\"9\"");
            case "plan" -> SUBSCRIPTION.replace("MONTHLY", "YEARLY");
            case "subscription currency" -> SUBSCRIPTION.replaceFirst("gbp", "usd");
            case "line currency" -> SUBSCRIPTION.replace("\"price\":{\"currency\":\"gbp\"", "\"price\":{\"currency\":\"eur\"");
            case "amount" -> SUBSCRIPTION.replace("1200", "10800");
            case "fractional" -> SUBSCRIPTION.replace("1200", "1200.5");
            case "interval" -> SUBSCRIPTION.replace("\"month\"", "\"year\"");
            case "interval count" -> SUBSCRIPTION.replace("\"interval_count\":1", "\"interval_count\":2");
            case "quantity" -> SUBSCRIPTION.replace("\"quantity\":1", "\"quantity\":2");
            case "pagination" -> SUBSCRIPTION.replace("\"has_more\":false", "\"has_more\":true");
            case "extra line" -> SUBSCRIPTION.replace("\"data\":[", "\"data\":[{},");
            case "cancelled" -> SUBSCRIPTION.replace("\"active\"", "\"canceled\"");
            case "overdue" -> SUBSCRIPTION.replace("\"active\"", "\"past_due\"");
            case "expired" -> SUBSCRIPTION.replace("4102444800", "100");
            case "period conflict" -> SUBSCRIPTION.replace("\"items\":", "\"current_period_end\":4102444900,\"items\":");
            default -> SUBSCRIPTION.replace("\"cancel_at_period_end\":false", "\"cancel_at_period_end\":null");
        };
        assertThat(broken).isNotEqualTo(SUBSCRIPTION);
        assertThat(provider(SESSION, broken).verifyCheckoutSession(SESSION_ID).active()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"\"", "\"bad-attempt\"", "12"})
    void malformedAttemptIsNotLegacyCheckout(String value) {
        String paid = SESSION.replace("\"metadata\":{", "\"metadata\":{\"attemptId\":" + value + ",");
        assertThat(provider(paid).verifyCheckoutSession(SESSION_ID).active()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"open", "complete", "expired"})
    void inspectsOnlyTheBoundSessionAndOnlyResumesOpenCheckout(String status) {
        var provider = intercepted(chain -> {
            assertThat(chain.request().method()).isEqualTo("GET");
            assertThat(chain.request().url().encodedPath()).isEqualTo("/v1/checkout/sessions/" + SESSION_ID);
            return reply(chain.request(), 200, OPEN.replace("\"open\"", "\"" + status + "\""));
        });
        var result = provider.inspectCheckout(SESSION_ID, 5L, PlatformPlan.MONTHLY, ATTEMPT);
        assertThat(result.status()).isEqualTo(CheckoutSessionState.Status.valueOf(status.toUpperCase(java.util.Locale.ROOT)));
        assertThat(result.checkoutUrl()).isEqualTo(status.equals("open") ? CHECKOUT_URL : null);
    }

    @ParameterizedTest
    @ValueSource(strings = {"session", "account", "reference", "plan", "attempt", "legacy", "scope", "mode", "unknown"})
    void rejectsUnboundOrUnknownCheckoutState(String defect) {
        String body = switch (defect) {
            case "session" -> OPEN.replace(SESSION_ID, "cs_other");
            case "account" -> OPEN.replace("\"userId\":\"5\"", "\"userId\":\"6\"");
            case "reference" -> OPEN.replace("\"client_reference_id\":\"5\"", "\"client_reference_id\":\"7\"");
            case "plan" -> OPEN.replace("MONTHLY", "YEARLY");
            case "attempt" -> OPEN.replace(ATTEMPT.toString(), UUID.randomUUID().toString());
            case "legacy" -> OPEN.replace("attemptId", "oldKey");
            case "scope" -> OPEN.replace("platform_premium", "merch");
            case "mode" -> OPEN.replace("subscription", "payment");
            default -> OPEN.replace("\"open\"", "\"processing\"");
        };
        assertThatThrownBy(() -> provider(body).inspectCheckout(SESSION_ID, 5L, PlatformPlan.MONTHLY, ATTEMPT))
                .isInstanceOf(IllegalStateException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "http://checkout.stripe.com/c/pay/test", "https://checkout.stripe.com.evil.test/c/pay/test",
            "https://untrusted@checkout.stripe.com/c/pay/test", "https://checkout.stripe.com:8443/test", "/local", "bad url"})
    void rejectsUnsafeProviderLinksOnCreationAndResume(String url) {
        var provider = intercepted(chain -> reply(chain.request(), 200, OPEN.replace(CHECKOUT_URL, url)));
        assertThatThrownBy(() -> create(provider, PlatformPlan.MONTHLY)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> provider.inspectCheckout(SESSION_ID, 5L, PlatformPlan.MONTHLY, ATTEMPT))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void creationRejectsAnOpenSessionForAnotherAttempt() {
        var provider = intercepted(chain -> reply(chain.request(), 200,
                OPEN.replace(ATTEMPT.toString(), "00000000-0000-4000-8000-000000000002")));
        assertThatThrownBy(() -> create(provider, PlatformPlan.MONTHLY)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void expiresOnlyExactProviderSession() {
        var provider = intercepted(chain -> {
            assertThat(chain.request().method()).isEqualTo("POST");
            assertThat(chain.request().url().encodedPath()).isEqualTo("/v1/checkout/sessions/" + SESSION_ID + "/expire");
            return reply(chain.request(), 200, "{\"id\":\"cs_test_fixture\",\"status\":\"expired\"}");
        });
        provider.expireCheckout(SESSION_ID);
    }

    @ParameterizedTest
    @ValueSource(strings = {"malformed", "http", "missing", "wrong", "expired-duplicate", "already-paid", "open", "timeout"})
    void ambiguousExpiryMustNeverReleaseTheReservation(String defect) {
        var provider = intercepted(chain -> {
            if (defect.equals("timeout")) throw new java.io.IOException("sensitive fixture");
            String body = switch (defect) {
                case "malformed" -> "sensitive fixture";
                case "missing" -> "{\"status\":\"expired\"}";
                case "wrong" -> "{\"id\":\"cs_other\",\"status\":\"expired\"}";
                case "expired-duplicate" -> "{\"id\":\"cs_test_fixture\",\"status\":\"open\",\"status\":\"expired\"}";
                case "already-paid" -> OPEN.replace("\"open\"", "\"complete\"");
                case "http" -> OPEN.replace("\"open\"", "\"expired\"");
                default -> OPEN;
            };
            return reply(chain.request(), defect.equals("http") ? 409 : 200, body);
        });
        assertThatThrownBy(() -> provider.expireCheckout(SESSION_ID))
                .isInstanceOf(IllegalStateException.class).hasMessageNotContaining("sensitive fixture");
    }

    @Test
    void unsafeSessionIdsAreRejectedBeforeBuildingAProviderPath() {
        var provider = intercepted(chain -> { throw new AssertionError("Unexpected network request"); });
        String invalid = "cs_test/invalid";
        assertThatThrownBy(() -> provider.inspectCheckout(invalid, 5L, PlatformPlan.YEARLY, ATTEMPT))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> provider.expireCheckout(invalid)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> create(intercepted(chain -> reply(chain.request(), 200,
                OPEN.replace(SESSION_ID, invalid))), PlatformPlan.MONTHLY)).isInstanceOf(IllegalStateException.class);
    }
}
