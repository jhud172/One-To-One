package uk.ac.cf._5.group14.One_To_One.MerchOrders;

import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.OkHttpClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StripeMerchVerificationTest {
    private StripeMerchPaymentGateway gateway(String secret, MockEnvironment environment, boolean allowSimulation) {
        var gateway = new StripeMerchPaymentGateway();
        ReflectionTestUtils.setField(gateway, "secretKey", secret);
        ReflectionTestUtils.setField(gateway, "environment", environment);
        ReflectionTestUtils.setField(gateway, "simulationAllowed", allowSimulation);
        ReflectionTestUtils.setField(gateway, "client", new OkHttpClient.Builder().addInterceptor(chain -> {
            throw new AssertionError("Unexpected network request");
        }).build());
        return gateway;
    }

    private void assertHostedCallsBlocked(StripeMerchPaymentGateway gateway) {
        assertThatThrownBy(() -> gateway.createCheckoutSession(null, null, 1, null, null))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> gateway.verifyCheckoutSession("cs_test_owned"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(gateway.expireCheckoutSession("cs_test_owned")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"2bd", " 2BD ", "2Bd", " FALSE ", "", " "})
    void placeholdersDoNotEnableHostedOrSimulatedMerch(String secret) {
        var env = new MockEnvironment();
        env.setActiveProfiles("local");
        var gateway = gateway(secret, env, true);
        assertThat(gateway.isConfigured()).isFalse();
        assertThat(gateway.isSimulationMode()).isFalse();
        assertHostedCallsBlocked(gateway);
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "test"})
    void demoCheckoutRequiresExplicitOptInAndNeverSendsDemoValues(String profile) {
        var env = new MockEnvironment();
        env.setActiveProfiles(profile);
        assertThat(gateway("false", env, false).isConfigured()).isFalse();
        var gateway = gateway("false", env, true);
        assertThat(gateway.isConfigured()).isTrue();
        assertThat(gateway.isSimulationMode()).isTrue();
        assertHostedCallsBlocked(gateway);
    }

    @ParameterizedTest
    @ValueSource(strings = {"RENDER", "RENDER_INSTANCE_ID", "RENDER_SERVICE_ID", "RENDER_EXTERNAL_URL", "RENDER_EXTERNAL_HOSTNAME"})
    void renderCannotGrantSimulatedMerch(String marker) {
        var env = new MockEnvironment().withProperty(marker, "true");
        env.setActiveProfiles("local");
        var gateway = gateway("false", env, true);
        assertThat(gateway.isConfigured()).isFalse();
        assertThat(gateway.isSimulationMode()).isFalse();
        assertHostedCallsBlocked(gateway);
    }

    @Test
    void unspecifiedAndMixedProfilesRejectSimulationAndPreserveHostedConfiguration() {
        var env = new MockEnvironment();
        assertThat(gateway("false", env, true).isConfigured()).isFalse();
        env.setActiveProfiles("local", "render");
        assertThat(gateway("false", env, true).isConfigured()).isFalse();
        var hosted = gateway("hosted-fixture", env, true);
        assertThat(hosted.isConfigured()).isTrue();
        assertThat(hosted.isSimulationMode()).isFalse();
    }

    @Test
    void retryRequestUsesStableKeyAndOrderSnapshotWithoutNetwork() throws Exception {
        var gateway = new StripeMerchPaymentGateway();
        ReflectionTestUtils.setField(gateway, "currency", "gbp");
        var product = new uk.ac.cf._5.group14.One_To_One.Merch.MerchProduct();
        product.setName("Original item"); product.setPrice(new java.math.BigDecimal("12.35"));
        var order = new MerchOrder(); order.setId(44L); order.setCreatedAt(java.time.Instant.parse("2026-10-04T12:00:00Z"));
        order.setCheckoutCurrency("gbp"); order.setCheckoutSuccessUrl("https://example.test/success");
        order.setCheckoutCancelUrl("https://example.test/cancel");
        var item = new MerchOrderItem(); item.setProduct(product); item.setQuantity(2);
        item.setProductNameSnapshot(product.getName()); item.setPriceSnapshot(product.getPrice()); order.getItems().add(item);
        var first = gateway.buildCheckoutRequest(order, "https://example.test/success", "https://example.test/cancel");
        product.setName("Changed live product"); product.setPrice(new java.math.BigDecimal("99.99"));
        ReflectionTestUtils.setField(gateway, "currency", "eur");
        var retry = gateway.buildCheckoutRequest(order, "https://example.test/changed", "https://example.test/changed");
        var originalBody = new okio.Buffer(); first.body().writeTo(originalBody);
        var retryBody = new okio.Buffer(); retry.body().writeTo(retryBody);
        assertThat(first.header("Authorization")).isNull();
        assertThat(first.header("Idempotency-Key")).isEqualTo("merch-checkout-44");
        assertThat(retry.header("Idempotency-Key")).isEqualTo(first.header("Idempotency-Key"));
        assertThat(retryBody.readUtf8()).isEqualTo(originalBody.readUtf8()).contains("1235").contains("Original%20item");
    }

    @Test
    void completedUnpaidAndUnmatchedSessionsCannotConfirmAnOrder() {
        var root = new ObjectMapper().createObjectNode();
        root.put("id", "cs_test_owned"); root.put("mode", "payment"); root.put("status", "complete");
        root.put("payment_status", "unpaid"); root.putObject("metadata").put("scope", "merch");
        assertThat(StripeMerchPaymentGateway.isPaidMerchSession(root, "cs_test_owned")).isFalse();
        root.put("payment_status", "paid");
        assertThat(StripeMerchPaymentGateway.isPaidMerchSession(root, "cs_test_owned")).isTrue();
        assertThat(StripeMerchPaymentGateway.isPaidMerchSession(root, "cs_test_other")).isFalse();
        root.put("mode", "subscription");
        assertThat(StripeMerchPaymentGateway.isPaidMerchSession(root, "cs_test_owned")).isFalse();
    }
}
