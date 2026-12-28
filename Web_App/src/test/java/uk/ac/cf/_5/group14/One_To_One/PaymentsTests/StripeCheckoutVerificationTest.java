package uk.ac.cf._5.group14.One_To_One.PaymentsTests;

import okhttp3.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import uk.ac.cf._5.group14.One_To_One.Payments.StripePaymentProviderService;
import uk.ac.cf._5.group14.One_To_One.Payments.CheckoutPlanInfo;
import uk.ac.cf._5.group14.One_To_One.Users.User;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformPlan;

import static org.assertj.core.api.Assertions.assertThat;

class StripeCheckoutVerificationTest {
    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"MONTHLY,12,1200,month", "YEARLY,108,10800,year"})
    void displayedPricesAndRetryKeysMatchHostedCheckout(PlatformPlan plan, String pounds, String pence, String period) {
        var provider = new StripePaymentProviderService();
        ReflectionTestUtils.setField(provider, "secretKey", "checkout-fixture");
        ReflectionTestUtils.setField(provider, "webhookSecret", "signing-fixture");
        var member = new User();
        member.setId(5L);
        var client = new OkHttpClient.Builder().addInterceptor(chain -> {
            Request request = chain.request();
            assertThat(request.header("Idempotency-Key")).startsWith("premium-5-" + plan.name() + "-");
            FormBody body = (FormBody) request.body();
            var fields = new java.util.HashMap<String, String>();
            for (int i = 0; i < body.size(); ++i) fields.put(body.name(i), body.value(i));
            assertThat(fields).containsEntry("line_items[0][price_data][unit_amount]", pence)
                    .containsEntry("line_items[0][price_data][currency]", "gbp")
                    .containsEntry("line_items[0][price_data][recurring][interval]", period);
            String response = "{\"id\":\"cs_fixture\",\"url\":\"https://checkout.example.test/fixture\"}";
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200)
                    .message("Local checkout").body(ResponseBody.create(response, MediaType.get("application/json"))).build();
        }).build();
        ReflectionTestUtils.setField(provider, "client", client);
        assertThat(CheckoutPlanInfo.forPlan(plan).getAmount()).isEqualTo(pounds);
        assertThat(CheckoutPlanInfo.YEARLY.getAnnualSaving()).isEqualTo("36");
        provider.createCheckoutSession(member, plan, "https://example.test/success", "https://example.test/cancel");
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
    @ValueSource(strings = {"", "   ", "False", " false "})
    void hostedCheckoutRequiresSignedUpdatesButLocalSimulationDoesNot(String missing) {
        var provider = new StripePaymentProviderService();
        ReflectionTestUtils.setField(provider, "secretKey", "checkout-fixture");
        ReflectionTestUtils.setField(provider, "webhookSecret", missing);
        assertThat(provider.isConfigured()).isFalse();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> provider.createCheckoutSession(
                new User(), PlatformPlan.MONTHLY, "https://example.test/success", "https://example.test/cancel"))
                .isInstanceOf(IllegalStateException.class);
        ReflectionTestUtils.setField(provider, "secretKey", "false");
        assertThat(provider.isConfigured()).isTrue();
        assertThat(provider.isSimulationMode()).isTrue();
    }

    private static final String SESSION = """
            {"status":"complete","payment_status":"paid","mode":"subscription",
             "customer":"cus_test","subscription":"sub_test","client_reference_id":"5",
             "metadata":{"scope":"platform_premium","userId":"5","plan":"MONTHLY"}}
            """;

    private StripePaymentProviderService provider(String sessionBody) {
        var provider = new StripePaymentProviderService();
        ReflectionTestUtils.setField(provider, "secretKey", "local-checkout-fixture");
        var interceptedClient = new OkHttpClient.Builder().addInterceptor(chain -> {
            String body = chain.request().url().encodedPath().contains("/checkout/sessions/")
                    ? sessionBody : "{\"status\":\"active\",\"items\":{\"data\":[{\"current_period_end\":1900000000}]}}";
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200)
                    .message("Local test fixture").body(ResponseBody.create(body, MediaType.get("application/json"))).build();
        }).build();
        ReflectionTestUtils.setField(provider, "client", interceptedClient);
        return provider;
    }

    @Test
    void verifiedPaidSessionCarriesItsAuthoritativeOwnerAndPlan() {
        var result = provider(SESSION).verifyCheckoutSession("cs_test_fixture");
        assertThat(result.active()).isTrue();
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
}
