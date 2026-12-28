package uk.ac.cf._5.group14.One_To_One.PaymentsTests;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import uk.ac.cf._5.group14.One_To_One.Payments.PaymentProviderService;
import uk.ac.cf._5.group14.One_To_One.Payments.PaymentSubscriptionState;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformSubscriptionStatus;
import uk.ac.cf._5.group14.One_To_One.Payments.PremiumCheckoutService;
import uk.ac.cf._5.group14.One_To_One.Payments.PaymentSubscriptionVerification;
import uk.ac.cf._5.group14.One_To_One.Payments.StripeWebhookHandlingResult;
import uk.ac.cf._5.group14.One_To_One.Payments.StripeWebhookEventStore;
import uk.ac.cf._5.group14.One_To_One.Payments.StripeWebhookService;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformPlan;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformSubscription;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformSubscriptionService;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StripeWebhookServiceTest {

    @Mock
    private PlatformSubscriptionService platformSubscriptionService;

    @Mock
    private PaymentProviderService paymentProviderService;

    @Mock
    private PremiumCheckoutService premiumCheckout;

    @Mock
    private StripeWebhookEventStore eventStore;

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"checkout.session.completed", "checkout.session.async_payment_succeeded"})
    void handleWebhook_activatesSubscriptionOnCompletedCheckoutSession(String eventType) throws Exception {
        StripeWebhookService service = new StripeWebhookService(
                platformSubscriptionService,
                paymentProviderService, premiumCheckout,
                eventStore,
                Clock.systemUTC());
        ReflectionTestUtils.setField(service, "webhookSecret", "whsec_test");

        String payload = """
                {
                  "type": "%s",
                  "data": {
                    "object": {
                      "id": "cs_test_123",
                      "client_reference_id": "9",
                      "metadata": {
                        "scope": "platform_premium",
                        "plan": "MONTHLY",
                        "userId": "9"
                      }
                    }
                  }
                }
                """.formatted(eventType);

        var verified = new PaymentSubscriptionVerification(true, "Stripe", "cus_1", "sub_1",
                Instant.parse("2026-04-27T00:00:00Z"), "Subscription activated.", 9L, PlatformPlan.MONTHLY);
        when(paymentProviderService.verifyCheckoutSession("cs_test_123")).thenReturn(verified);
        var current = new PlatformSubscription();
        current.setUserId(9L);
        current.setProviderCustomerId("cus_1");
        current.setProviderSubId("sub_1");
        current.setPlan(PlatformPlan.MONTHLY);
        when(premiumCheckout.activate("cs_test_123", verified)).thenReturn(current);

        StripeWebhookHandlingResult result = service.handleWebhook(payload, signature("whsec_test", payload, currentTimestamp()));

        assertThat(result.accepted()).isTrue();
        assertThat(result.message()).contains("activated");
        verify(premiumCheckout).activate("cs_test_123", verified);
    }

    @Test
    void handleWebhook_syncsExistingSubscriptionFromProviderUpdate() throws Exception {
        linkSubscription("sub_1");
        when(paymentProviderService.currentSubscriptionState("sub_1", "cus_fixture"))
                .thenReturn(new PaymentSubscriptionState(PlatformSubscriptionStatus.EXPIRES, PERIOD_END));
        StripeWebhookService service = new StripeWebhookService(
                platformSubscriptionService,
                paymentProviderService, premiumCheckout,
                eventStore,
                Clock.systemUTC());
        ReflectionTestUtils.setField(service, "webhookSecret", "whsec_test");

        String payload = """
                {
                  "type": "customer.subscription.updated",
                  "data": {
                    "object": {
                      "id": "sub_1",
                      "status": "active",
                      "cancel_at_period_end": true,
                      "current_period_end": 1777248000
                    }
                  }
                }
                """;

        StripeWebhookHandlingResult result = service.handleWebhook(payload, signature("whsec_test", payload, currentTimestamp()));

        assertThat(result.accepted()).isTrue();
        verify(platformSubscriptionService).syncProviderSubscription(
                "sub_1",
                Instant.ofEpochSecond(1777248000L),
                true,
                true);
    }

    @Test
    void handleWebhook_processesTheSameStripeEventOnlyOnce() throws Exception {
        linkSubscription("sub_1");
        when(paymentProviderService.currentSubscriptionState("sub_1", "cus_fixture"))
                .thenReturn(new PaymentSubscriptionState(PlatformSubscriptionStatus.ACTIVE, PERIOD_END));
        StripeWebhookService service = new StripeWebhookService(
                platformSubscriptionService,
                paymentProviderService, premiumCheckout,
                eventStore,
                Clock.systemUTC());
        ReflectionTestUtils.setField(service, "webhookSecret", "whsec_test");

        String payload = """
                {
                  "id": "evt_duplicate_1",
                  "type": "customer.subscription.updated",
                  "data": {
                    "object": {
                      "id": "sub_1",
                      "status": "active",
                      "cancel_at_period_end": false,
                      "current_period_end": 1777248000
                    }
                  }
                }
                """;
        String timestamp = currentTimestamp();
        String signature = signature("whsec_test", payload, timestamp);
        when(eventStore.hasProcessed("evt_duplicate_1")).thenReturn(false, true);

        StripeWebhookHandlingResult first = service.handleWebhook(payload, signature);
        StripeWebhookHandlingResult duplicate = service.handleWebhook(payload, signature);

        assertThat(first.accepted()).isTrue();
        assertThat(duplicate.accepted()).isTrue();
        assertThat(duplicate.message()).containsIgnoringCase("duplicate");
        verify(platformSubscriptionService, times(1)).syncProviderSubscription(
                "sub_1",
                Instant.ofEpochSecond(1777248000L),
                false,
                true);
    }

    @Test
    void handleWebhook_appliesPaymentFailureAndSuccessfulRetry() throws Exception {
        linkSubscription("sub_1");
        when(paymentProviderService.currentSubscriptionState("sub_1", "cus_fixture"))
                .thenReturn(new PaymentSubscriptionState(PlatformSubscriptionStatus.PAST_DUE, null),
                        new PaymentSubscriptionState(PlatformSubscriptionStatus.ACTIVE, PERIOD_END));
        StripeWebhookService service = new StripeWebhookService(
                platformSubscriptionService,
                paymentProviderService, premiumCheckout,
                eventStore,
                Clock.systemUTC());
        ReflectionTestUtils.setField(service, "webhookSecret", "whsec_test");

        String failedPayload = """
                {
                  "id": "evt_invoice_failed_1",
                  "type": "invoice.payment_failed",
                  "data": {
                    "object": {
                      "subscription": "sub_1"
                    }
                  }
                }
                """;
        String succeededPayload = """
                {
                  "id": "evt_invoice_succeeded_1",
                  "type": "invoice.payment_succeeded",
                  "data": {
                    "object": {
                      "subscription": "sub_1"
                    }
                  }
                }
                """;

        StripeWebhookHandlingResult failed = service.handleWebhook(
                failedPayload,
                signature("whsec_test", failedPayload, currentTimestamp()));
        StripeWebhookHandlingResult retried = service.handleWebhook(
                succeededPayload,
                signature("whsec_test", succeededPayload, currentTimestamp()));

        assertThat(failed.accepted()).isTrue();
        assertThat(retried.accepted()).isTrue();
        verify(platformSubscriptionService).markPaymentFailed("sub_1");
        verify(platformSubscriptionService).syncProviderSubscription("sub_1", PERIOD_END, false, true);
    }

    @Test
    void placeholderSigningSecretIsRejectedBeforeProcessingThePayload() throws Exception {
        var service = new StripeWebhookService(platformSubscriptionService, paymentProviderService, premiumCheckout,
                eventStore, Clock.systemUTC());
        ReflectionTestUtils.setField(service, "webhookSecret", " 2Bd ");
        String payload = """
                {"id":"evt_placeholder","type":"invoice.payment_failed","data":{"object":{"subscription":"sub_1"}}}
                """;
        assertThat(service.isConfigured()).isFalse();
        assertThat(service.handleWebhook(payload, signature("2Bd", payload, currentTimestamp())).accepted()).isFalse();
        org.mockito.Mockito.verifyNoInteractions(platformSubscriptionService, paymentProviderService, premiumCheckout, eventStore);
    }

    @Test
    void handleWebhook_rejectsInvalidSignature() {
        StripeWebhookService service = new StripeWebhookService(
                platformSubscriptionService,
                paymentProviderService, premiumCheckout,
                eventStore,
                Clock.systemUTC());
        ReflectionTestUtils.setField(service, "webhookSecret", "whsec_test");

        StripeWebhookHandlingResult result = service.handleWebhook("{\"type\":\"checkout.session.completed\"}", "t=1,v1=invalid");

        assertThat(result.accepted()).isFalse();
        assertThat(result.message()).contains("signature");
    }

    @Test
    void handleWebhook_rejectsAValidButStaleSignature() throws Exception {
        StripeWebhookService service = new StripeWebhookService(
                platformSubscriptionService,
                paymentProviderService, premiumCheckout,
                eventStore,
                Clock.systemUTC());
        ReflectionTestUtils.setField(service, "webhookSecret", "whsec_test");
        String payload = "{\"type\":\"sandbox.replay\"}";
        String staleTimestamp = String.valueOf(Instant.now().minusSeconds(301).getEpochSecond());

        StripeWebhookHandlingResult result = service.handleWebhook(
                payload,
                signature("whsec_test", payload, staleTimestamp));

        assertThat(result.accepted()).isFalse();
        assertThat(result.message()).contains("signature");
    }

    @Test
    void pastDueUpdateDoesNotReportACancelledSubscription() throws Exception {
        linkSubscription("sub_overdue");
        when(paymentProviderService.currentSubscriptionState("sub_overdue", "cus_fixture"))
                .thenReturn(new PaymentSubscriptionState(PlatformSubscriptionStatus.PAST_DUE, PERIOD_END));
        var service = new StripeWebhookService(platformSubscriptionService, paymentProviderService, premiumCheckout, eventStore, Clock.systemUTC());
        ReflectionTestUtils.setField(service, "webhookSecret", "whsec_test");
        String payload = """
                {"type":"customer.subscription.updated","data":{"object":{"id":"sub_overdue","status":"past_due"}}}
                """;
        var result = service.handleWebhook(payload, signature("whsec_test", payload, currentTimestamp()));
        assertThat(result.accepted()).isTrue();
        verify(platformSubscriptionService).findByProviderSubscriptionId("sub_overdue");
        verify(platformSubscriptionService).markPaymentFailed("sub_overdue");
        org.mockito.Mockito.verifyNoMoreInteractions(platformSubscriptionService);
    }

    private static final Instant PERIOD_END = Instant.ofEpochSecond(1777248000L);

    private void linkSubscription(String id) {
        var linked = new PlatformSubscription();
        linked.setProviderSubId(id);
        linked.setProviderCustomerId("cus_fixture");
        when(platformSubscriptionService.findByProviderSubscriptionId(id)).thenReturn(java.util.Optional.of(linked));
    }

    private StripeWebhookHandlingResult deliverInvoice(String eventType) throws Exception {
        var service = new StripeWebhookService(platformSubscriptionService, paymentProviderService, premiumCheckout,
                eventStore, Clock.systemUTC());
        ReflectionTestUtils.setField(service, "webhookSecret", "whsec_test");
        String payload = """
                {"id":"evt_late","type":"%s","data":{"object":{"parent":{"subscription_details":{"subscription":"sub_1"}}}}}
                """.formatted(eventType);
        return service.handleWebhook(payload, signature("whsec_test", payload, currentTimestamp()));
    }

    @Test
    void delayedInvoiceFailureDoesNotUndoRecovery() throws Exception {
        linkSubscription("sub_1");
        when(paymentProviderService.currentSubscriptionState("sub_1", "cus_fixture"))
                .thenReturn(new PaymentSubscriptionState(PlatformSubscriptionStatus.ACTIVE, PERIOD_END));
        assertThat(deliverInvoice("invoice.payment_failed").accepted()).isTrue();
        verify(platformSubscriptionService).syncProviderSubscription("sub_1", PERIOD_END, false, true);
        verify(platformSubscriptionService, org.mockito.Mockito.never()).markPaymentFailed("sub_1");
    }

    @Test
    void delayedInvoiceSuccessCannotRestoreOverdueAccess() throws Exception {
        linkSubscription("sub_1");
        when(paymentProviderService.currentSubscriptionState("sub_1", "cus_fixture"))
                .thenReturn(new PaymentSubscriptionState(PlatformSubscriptionStatus.PAST_DUE, null));
        assertThat(deliverInvoice("invoice.payment_succeeded").accepted()).isTrue();
        verify(platformSubscriptionService).findByProviderSubscriptionId("sub_1");
        verify(platformSubscriptionService).markPaymentFailed("sub_1");
        org.mockito.Mockito.verifyNoMoreInteractions(platformSubscriptionService);
    }

    @Test
    void unrelatedInvoiceDoesNotFetchOrChangeSubscription() throws Exception {
        assertThat(deliverInvoice("invoice.payment_failed").accepted()).isTrue();
        verify(platformSubscriptionService).findByProviderSubscriptionId("sub_1");
        org.mockito.Mockito.verifyNoMoreInteractions(platformSubscriptionService, paymentProviderService);
    }

    @Test
    void failedProviderReadLeavesEventRetryableAndAccessUnchanged() throws Exception {
        linkSubscription("sub_1");
        when(paymentProviderService.currentSubscriptionState("sub_1", "cus_fixture"))
                .thenThrow(new IllegalStateException("Provider unavailable"));
        assertThat(deliverInvoice("invoice.payment_failed").accepted()).isFalse();
        verify(eventStore).hasProcessed("evt_late");
        verify(platformSubscriptionService).findByProviderSubscriptionId("sub_1");
        org.mockito.Mockito.verifyNoMoreInteractions(eventStore, platformSubscriptionService);
    }

    private String currentTimestamp() {
        return String.valueOf(Instant.now().getEpochSecond());
    }

    private String signature(String secret, String payload, String timestamp) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = mac.doFinal((timestamp + "." + payload).getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder(digest.length * 2);
        for (byte b : digest) {
            hex.append(String.format("%02x", b));
        }
        return "t=" + timestamp + ",v1=" + hex;
    }
}
