package uk.ac.cf._5.group14.One_To_One.PaymentsTests;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import uk.ac.cf._5.group14.One_To_One.Payments.PaymentProviderService;
import uk.ac.cf._5.group14.One_To_One.Payments.PaymentSubscriptionUpdate;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformPlan;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformSubscription;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformSubscriptionController;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformSubscriptionService;
import uk.ac.cf._5.group14.One_To_One.Users.AuthHelper;
import uk.ac.cf._5.group14.One_To_One.Users.Role;
import uk.ac.cf._5.group14.One_To_One.Users.User;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlatformSubscriptionControllerTest {

    @Mock
    private AuthHelper authHelper;

    @Mock
    private PlatformSubscriptionService subscriptionService;

    @Mock
    private PaymentProviderService paymentProviderService;

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(PlatformPlan.class)
    void profilePlanPostsCannotGrantAccessOrChangeBilling(PlatformPlan supplied) {
        var controller = new PlatformSubscriptionController(authHelper, subscriptionService, paymentProviderService);
        var redirect = new RedirectAttributesModelMap();
        assertThat(controller.updatePlan(supplied, redirect)).isEqualTo("redirect:/pricing");
        assertThat(redirect.getFlashAttributes()).containsKey("pricingError").doesNotContainKey("subscriptionUpdated");
        org.mockito.Mockito.verifyNoInteractions(subscriptionService, paymentProviderService);
    }

    @Test
    void cancellationIsConfirmedWithStripeBeforeLocalStateChanges() {
        User user = new User();
        user.setId(7L);
        PlatformSubscription subscription = new PlatformSubscription();
        subscription.setUserId(7L);
        subscription.setPlan(PlatformPlan.MONTHLY);
        subscription.setProviderSubId("sub_test_1");
        Instant periodEnd = Instant.parse("2026-08-28T00:00:00Z");

        when(authHelper.getAuthenticatedUser()).thenReturn(user);
        when(subscriptionService.findByUserId(7L)).thenReturn(Optional.of(subscription));
        when(paymentProviderService.updateSubscriptionCancellation("sub_test_1", true))
                .thenReturn(new PaymentSubscriptionUpdate(true, true, periodEnd, "Updated."));
        when(subscriptionService.updateCancelAtPeriodEnd(7L, "sub_test_1", true, periodEnd))
                .thenReturn(Optional.of(subscription));

        RedirectAttributesModelMap redirectAttributes = new RedirectAttributesModelMap();
        PlatformSubscriptionController controller = new PlatformSubscriptionController(
                authHelper,
                subscriptionService,
                paymentProviderService);

        String view = controller.toggleCancel(true, redirectAttributes);

        assertThat(view).isEqualTo("redirect:/profile");
        assertThat(redirectAttributes.getFlashAttributes().get("subscriptionUpdated")).isEqualTo(true);
        var calls = org.mockito.Mockito.inOrder(paymentProviderService, subscriptionService);
        calls.verify(paymentProviderService).updateSubscriptionCancellation("sub_test_1", true);
        calls.verify(subscriptionService).updateCancelAtPeriodEnd(7L, "sub_test_1", true, periodEnd);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = Role.class, names = {"TRAINER", "GYM_ADMIN"})
    void nonClientRolesReturnToPricingForRenewalControls(Role role) {
        var user = new User();
        user.setId(7L);
        user.setRole(role);
        var subscription = new PlatformSubscription();
        subscription.setUserId(7L);
        subscription.setPlan(PlatformPlan.MONTHLY);
        subscription.setProviderSubId("sim-sub-7");
        when(paymentProviderService.isSimulationMode()).thenReturn(true);
        when(subscriptionService.updateCancelAtPeriodEnd(7L, "sim-sub-7", true, null)).thenReturn(Optional.of(subscription));
        when(authHelper.getAuthenticatedUser()).thenReturn(user);
        when(subscriptionService.findByUserId(7L)).thenReturn(Optional.of(subscription));
        var controller = new PlatformSubscriptionController(authHelper, subscriptionService, paymentProviderService);
        var redirect = new RedirectAttributesModelMap();

        assertThat(controller.toggleCancel(true, redirect)).isEqualTo("redirect:/pricing");
        assertThat(redirect.getFlashAttributes().get("subscriptionUpdated")).isEqualTo(true);
        verify(subscriptionService).updateCancelAtPeriodEnd(7L, "sim-sub-7", true, null);
        verify(paymentProviderService, never()).updateSubscriptionCancellation(any(), anyBoolean());
    }

    @Test
    void providerFailureDoesNotChangeLocalCancellationState() {
        User user = new User();
        user.setId(7L);
        PlatformSubscription subscription = new PlatformSubscription();
        subscription.setUserId(7L);
        subscription.setProviderSubId("sub_test_1");

        when(authHelper.getAuthenticatedUser()).thenReturn(user);
        when(subscriptionService.findByUserId(7L)).thenReturn(Optional.of(subscription));
        when(paymentProviderService.updateSubscriptionCancellation("sub_test_1", true))
                .thenReturn(new PaymentSubscriptionUpdate(false, true, null, "Stripe rejected the update."));

        RedirectAttributesModelMap redirectAttributes = new RedirectAttributesModelMap();
        PlatformSubscriptionController controller = new PlatformSubscriptionController(
                authHelper,
                subscriptionService,
                paymentProviderService);

        controller.toggleCancel(true, redirectAttributes);

        assertThat(redirectAttributes.getFlashAttributes().get("subscriptionError"))
                .isEqualTo("Stripe rejected the update.");
        verify(subscriptionService, never()).syncProviderSubscription(
                "sub_test_1",
                null,
                true,
                true);
        verify(subscriptionService, never()).updateCancelAtPeriodEnd(any(), any(), anyBoolean(), any());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void neverConfirmsAnUpdateIfTheSubscriptionChangedDuringTheProviderCall(boolean cancel) {
        var subscription = loadSubscription("sub_before");
        Instant end = Instant.now().plusSeconds(86400);
        when(paymentProviderService.updateSubscriptionCancellation("sub_before", cancel)).thenAnswer(call -> {
            subscription.setProviderSubId("sub_replacement");
            return new PaymentSubscriptionUpdate(true, cancel, end, "Confirmed");
        });
        when(subscriptionService.updateCancelAtPeriodEnd(7L, "sub_before", cancel, end)).thenReturn(Optional.empty());
        var redirect = toggle(cancel);
        verify(subscriptionService).updateCancelAtPeriodEnd(7L, "sub_before", cancel, end);
        assertThat(redirect.getFlashAttributes()).containsKey("subscriptionError").doesNotContainKey("subscriptionUpdated");
    }

    @Test
    void successfulProviderResponseMustActuallyConfirmTheRequestedChange() {
        loadSubscription("sub_before");
        when(paymentProviderService.updateSubscriptionCancellation("sub_before", false))
                .thenReturn(new PaymentSubscriptionUpdate(true, true, null, "Still cancelling"));
        var redirect = toggle(false);
        assertThat(redirect.getFlashAttributes()).containsKey("subscriptionError").doesNotContainKey("subscriptionUpdated");
        verify(subscriptionService, never()).updateCancelAtPeriodEnd(any(), any(), anyBoolean(), any());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "sim-sub-7"})
    void hostedModeDoesNotAcceptMissingOrSimulatedSubscriptions(String providerId) {
        loadSubscription(providerId);
        assertRenewalRefusedWithoutWrite();
    }

    @Test
    void simulationCannotUpdateRealSubscriptions() {
        loadSubscription("sub_live");
        when(paymentProviderService.isSimulationMode()).thenReturn(true);
        assertRenewalRefusedWithoutWrite();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "sim-sub-7"})
    void simulationRetainsLocalRenewalForMissingOrSimulatedIds(String providerId) {
        var subscription = loadSubscription(providerId);
        when(paymentProviderService.isSimulationMode()).thenReturn(true);
        when(subscriptionService.updateCancelAtPeriodEnd(7L, providerId, false, null))
                .thenReturn(Optional.of(subscription));
        var redirect = toggle(false);
        assertThat(redirect.getFlashAttributes().get("subscriptionUpdated")).isEqualTo(true);
        verify(paymentProviderService, never()).updateSubscriptionCancellation(any(), anyBoolean());
    }

    private PlatformSubscription loadSubscription(String providerId) {
        var user = new User();
        user.setId(7L);
        var subscription = new PlatformSubscription();
        subscription.setUserId(7L);
        subscription.setPlan(PlatformPlan.MONTHLY);
        subscription.setProviderSubId(providerId);
        when(authHelper.getAuthenticatedUser()).thenReturn(user);
        when(subscriptionService.findByUserId(7L)).thenReturn(Optional.of(subscription));
        return subscription;
    }

    private RedirectAttributesModelMap toggle(boolean cancel) {
        var redirect = new RedirectAttributesModelMap();
        var controller = new PlatformSubscriptionController(authHelper, subscriptionService, paymentProviderService);
        assertThat(controller.toggleCancel(cancel, redirect)).isEqualTo("redirect:/profile");
        return redirect;
    }

    private void assertRenewalRefusedWithoutWrite() {
        var redirect = toggle(true);
        assertThat(redirect.getFlashAttributes()).containsKey("subscriptionError").doesNotContainKey("subscriptionUpdated");
        verify(paymentProviderService, never()).updateSubscriptionCancellation(any(), anyBoolean());
        verify(subscriptionService, never()).updateCancelAtPeriodEnd(any(), any(), anyBoolean(), any());
        verify(subscriptionService, never()).syncProviderSubscription(any(), any(), anyBoolean(), anyBoolean());
    }
}
