package uk.ac.cf._5.group14.One_To_One.PaymentsTests;

import java.time.Clock;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import uk.ac.cf._5.group14.One_To_One.Payments.CheckoutSessionState;
import uk.ac.cf._5.group14.One_To_One.Payments.PaymentCheckoutSession;
import uk.ac.cf._5.group14.One_To_One.Payments.PaymentProviderService;
import uk.ac.cf._5.group14.One_To_One.Payments.PaymentSubscriptionVerification;
import uk.ac.cf._5.group14.One_To_One.Payments.PremiumCheckoutService;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformPlan;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformSubscriptionRepository;
import uk.ac.cf._5.group14.One_To_One.Users.User;
import uk.ac.cf._5.group14.One_To_One.Users.UserRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.ac.cf._5.group14.One_To_One.Payments.CheckoutSessionState.Status.COMPLETE;
import static uk.ac.cf._5.group14.One_To_One.Payments.CheckoutSessionState.Status.EXPIRED;
import static uk.ac.cf._5.group14.One_To_One.Payments.CheckoutSessionState.Status.OPEN;
import static uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformPlan.MONTHLY;
import static uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformPlan.YEARLY;

@SpringBootTest
@ActiveProfiles("test")
class PremiumCheckoutIntegrationTest {
    private static final String SUCCESS = "https://example.invalid/pricing/checkout/success?session_id={CHECKOUT_SESSION_ID}";
    private static final String CANCEL = "https://example.invalid/pricing/checkout/cancel";
    private static final PaymentCheckoutSession FIRST = session("cs_test_first");
    private static final PaymentCheckoutSession SECOND = session("cs_test_second");

    @Autowired PremiumCheckoutService checkout;
    @Autowired PlatformSubscriptionRepository subscriptions;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;
    @Autowired Clock clock;
    @MockitoBean PaymentProviderService provider;

    private final List<Long> fixtureIds = new ArrayList<>();
    private User client;

    @BeforeEach
    void setUp() {
        client = newClient();
        when(provider.providerName()).thenReturn("Stripe");
    }

    // Each service operation must commit independently, just as two browser requests would.
    // Remove only our own synthetic users and their cascading checkout and subscription rows.
    @AfterEach
    void removeFixtures() {
        fixtureIds.forEach(id -> jdbc.update("delete from users where id = ?", id));
    }

    @Test
    void concurrentFirstRequestsCannotReserveTwoPlansOrUseTwoProviderKeys() throws Exception {
        var enteredProvider = new CountDownLatch(1);
        var finishProvider = new CountDownLatch(1);
        var first = new AtomicBoolean(true);
        when(provider.createCheckoutSession(any(), eq(MONTHLY), anyString(), anyString(), any(UUID.class)))
                .thenAnswer(invocation -> {
                    if (first.getAndSet(false)) {
                        enteredProvider.countDown();
                        assertThat(finishProvider.await(10, TimeUnit.SECONDS)).isTrue();
                    }
                    return FIRST;
                });
        when(provider.inspectCheckout(eq(FIRST.reference()), eq(client.getId()), eq(MONTHLY), any(UUID.class)))
                .thenReturn(new CheckoutSessionState(OPEN, FIRST.checkoutUrl()));

        try (var executor = Executors.newSingleThreadExecutor()) {
            var original = executor.submit(() -> start(MONTHLY));
            UUID committed;
            try {
                assertThat(enteredProvider.await(5, TimeUnit.SECONDS)).isTrue();
                committed = key();
                assertThatIllegalStateException().isThrownBy(() -> start(YEARLY));
                assertThat(start(MONTHLY).reference()).isEqualTo(FIRST.reference());
            } finally {
                finishProvider.countDown();
            }
            assertThat(original.get(5, TimeUnit.SECONDS).reference()).isEqualTo(FIRST.reference());
            var attempts = ArgumentCaptor.forClass(UUID.class);
            verify(provider, times(2)).createCheckoutSession(any(), eq(MONTHLY), eq(SUCCESS), eq(CANCEL), attempts.capture());
            assertThat(attempts.getAllValues()).containsExactly(committed, committed);
            verify(provider, never()).createCheckoutSession(any(), eq(YEARLY), anyString(), anyString(), any());
            assertThat(key()).isEqualTo(committed);
            assertThat(storedSession()).isEqualTo(FIRST.reference());
        }
    }

    @Test
    void ambiguousProviderResultSurvivesFiveMinutesAndReusesTheOriginalUrlsAndKey() {
        when(provider.createCheckoutSession(any(), eq(MONTHLY), eq(SUCCESS), eq(CANCEL), any(UUID.class)))
                .thenThrow(new IllegalStateException("Provider response lost")).thenReturn(FIRST);
        assertThatIllegalStateException().isThrownBy(() -> start(MONTHLY));
        UUID committed = key();
        assertThat(storedSession()).isNull();
        ageAttempt(Duration.ofMinutes(8));
        when(provider.inspectCheckout(FIRST.reference(), client.getId(), MONTHLY, committed))
                .thenReturn(new CheckoutSessionState(OPEN, FIRST.checkoutUrl()));

        PaymentCheckoutSession recovered = checkout.start(client, MONTHLY, SUCCESS + "&retry=true", CANCEL + "?retry=true");

        assertThat(recovered).isEqualTo(FIRST);
        verify(provider, times(2)).createCheckoutSession(any(), eq(MONTHLY), eq(SUCCESS), eq(CANCEL), eq(committed));
        verify(provider).inspectCheckout(FIRST.reference(), client.getId(), MONTHLY, committed);
        assertThat(storedSession()).isEqualTo(FIRST.reference());
        assertThat(key()).isEqualTo(committed);
    }

    @Test
    void unresolvedAttemptPastSafeRetryWindowRequiresReconciliation() {
        when(provider.createCheckoutSession(any(), any(), anyString(), anyString(), any()))
                .thenThrow(new IllegalStateException("Provider response lost"));
        assertThatIllegalStateException().isThrownBy(() -> start(YEARLY));
        UUID committed = key();
        ageAttempt(Duration.ofHours(23).plusMinutes(1));

        assertThatIllegalStateException().isThrownBy(() -> start(YEARLY));
        assertThatIllegalStateException().isThrownBy(() -> start(MONTHLY));

        verify(provider, times(1)).createCheckoutSession(any(), any(), anyString(), anyString(), any());
        assertThat(key()).isEqualTo(committed);
        assertThat(storedSession()).isNull();
        assertThat(subscriptions.findByUserId(client.getId())).isEmpty();
    }

    @Test
    void completedCheckoutBlocksBothPlansUntilVerifiedAndCannotChargeAnActiveAccountAgain() {
        UUID attempt = startFirst();
        when(provider.inspectCheckout(FIRST.reference(), client.getId(), MONTHLY, attempt))
                .thenReturn(new CheckoutSessionState(COMPLETE, null));
        assertThatIllegalStateException().isThrownBy(() -> start(MONTHLY));
        assertThatIllegalStateException().isThrownBy(() -> start(YEARLY));
        assertThat(subscriptions.findByUserId(client.getId())).isEmpty();
        assertThat(storedSession()).isEqualTo(FIRST.reference());

        var verified = verification(client, MONTHLY, attempt);
        var active = checkout.activate(FIRST.reference(), verified);
        assertThat(active.getProviderSubId()).isEqualTo(verified.subscriptionId());
        assertThat(active.getPlan()).isEqualTo(MONTHLY);
        assertThat(jdbc.queryForObject("select count(*) from platform_checkout_attempts where user_id = ?",
                Integer.class, client.getId())).isZero();
        assertThat(checkout.activate(FIRST.reference(), verified).getId()).isEqualTo(active.getId());
        assertThatIllegalStateException().isThrownBy(() -> start(MONTHLY));
        assertThatIllegalStateException().isThrownBy(() -> start(YEARLY));
        verify(provider, never()).expireCheckout(anyString());
        verify(provider, times(1)).createCheckoutSession(any(), any(), anyString(), anyString(), any());
        assertThat(subscriptions.findByUserId(client.getId()).orElseThrow().getId()).isEqualTo(active.getId());
    }

    @Test
    void verifiedCallbackCanResolveAnAmbiguousCreationBeforeTheBrowserCanRetry() {
        when(provider.createCheckoutSession(any(), any(), anyString(), anyString(), any()))
                .thenThrow(new IllegalStateException("Provider response lost"));
        assertThatIllegalStateException().isThrownBy(() -> start(MONTHLY));
        assertThat(storedSession()).isNull();
        var verified = verification(client, MONTHLY, key());

        checkout.activate(FIRST.reference(), verified);

        assertThat(subscriptions.findByUserId(client.getId()).orElseThrow().getProviderSubId())
                .isEqualTo(verified.subscriptionId());
        assertThatIllegalStateException().isThrownBy(() -> start(MONTHLY));
        verify(provider, times(1)).createCheckoutSession(any(), any(), anyString(), anyString(), any());
    }

    @Test
    void activationRequiresTheBoundUserPlanAttemptAndSession() {
        UUID attempt = startFirst();
        User other = newClient();
        assertThatIllegalStateException().isThrownBy(() ->
                checkout.activate(FIRST.reference(), verification(other, MONTHLY, attempt)));
        assertThatIllegalStateException().isThrownBy(() ->
                checkout.activate(FIRST.reference(), verification(client, YEARLY, attempt)));
        assertThatIllegalStateException().isThrownBy(() ->
                checkout.activate(FIRST.reference(), verification(client, MONTHLY, UUID.randomUUID())));
        assertThatIllegalStateException().isThrownBy(() ->
                checkout.activate(SECOND.reference(), verification(client, MONTHLY, attempt)));

        assertThat(subscriptions.findByUserId(client.getId())).isEmpty();
        assertThat(subscriptions.findByUserId(other.getId())).isEmpty();
        assertThat(key()).isEqualTo(attempt);
        assertThat(storedSession()).isEqualTo(FIRST.reference());
        assertThat(checkout.activate(FIRST.reference(), verification(client, MONTHLY, attempt)).getUserId())
                .isEqualTo(client.getId());
    }

    @Test
    void differentPlanCannotReplaceAnOpenCheckoutUntilExpirationSucceeds() {
        UUID first = startFirst();
        when(provider.inspectCheckout(FIRST.reference(), client.getId(), MONTHLY, first))
                .thenReturn(new CheckoutSessionState(OPEN, FIRST.checkoutUrl()));
        doThrow(new IllegalStateException("Expiry was not confirmed")).doNothing()
                .when(provider).expireCheckout(FIRST.reference());
        when(provider.createCheckoutSession(any(), eq(YEARLY), anyString(), anyString(), any())).thenReturn(SECOND);

        assertThatIllegalStateException().isThrownBy(() -> start(YEARLY));
        verify(provider, never()).createCheckoutSession(any(), eq(YEARLY), anyString(), anyString(), any());
        assertThat(key()).isEqualTo(first);
        assertThat(storedSession()).isEqualTo(FIRST.reference());

        assertThat(start(YEARLY)).isEqualTo(SECOND);
        verify(provider, times(2)).expireCheckout(FIRST.reference());
        assertThat(key()).isNotEqualTo(first);
        assertThat(storedSession()).isEqualTo(SECOND.reference());
    }

    @Test
    void delayedCallbackCannotReplaceTheNewReservationOrItsSubscription() {
        UUID first = startFirst();
        var stale = verification(client, MONTHLY, first);
        when(provider.inspectCheckout(FIRST.reference(), client.getId(), MONTHLY, first))
                .thenReturn(new CheckoutSessionState(EXPIRED, null));
        when(provider.createCheckoutSession(any(), eq(YEARLY), anyString(), anyString(), any())).thenReturn(SECOND);
        assertThat(start(YEARLY)).isEqualTo(SECOND);
        UUID second = key();
        assertThat(second).isNotEqualTo(first);

        assertThatIllegalStateException().isThrownBy(() -> checkout.activate(FIRST.reference(), stale));
        assertThat(key()).isEqualTo(second);
        assertThat(storedSession()).isEqualTo(SECOND.reference());
        var accepted = verification(client, YEARLY, second);
        checkout.activate(SECOND.reference(), accepted);
        assertThatIllegalStateException().isThrownBy(() -> checkout.activate(FIRST.reference(), stale));

        var subscription = subscriptions.findByUserId(client.getId()).orElseThrow();
        assertThat(subscription.getProviderSubId()).isEqualTo(accepted.subscriptionId());
        assertThat(subscription.getPlan()).isEqualTo(YEARLY);
    }

    @Test
    void retryReconcilesPaidSessionAfterLostReturnAndPreservesCancellation() {
        UUID attempt = startFirst();
        var settled = verification(client, MONTHLY, attempt);
        var paid = new PaymentSubscriptionVerification(true, "Stripe", settled.customerId(),
                settled.subscriptionId(), settled.currentPeriodEnd(), "Verified", client.getId(), MONTHLY,
                attempt.toString(), true);
        when(provider.inspectCheckout(FIRST.reference(), client.getId(), MONTHLY, attempt))
                .thenReturn(new CheckoutSessionState(COMPLETE, null));
        when(provider.verifyCheckoutSession(FIRST.reference())).thenReturn(paid);

        var result = start(YEARLY);
        assertThat(result.activated()).isTrue();
        assertThat(result.checkoutUrl()).isNull();
        var saved = subscriptions.findByUserId(client.getId()).orElseThrow();
        assertThat(saved.getPlan()).isEqualTo(MONTHLY);
        assertThat(saved.isCancelAtPeriodEnd()).isTrue();
        assertThat(saved.getStatus().name()).isEqualTo("EXPIRES");
        verify(provider, times(1)).createCheckoutSession(any(), any(), anyString(), anyString(), any());
        verify(provider, never()).expireCheckout(anyString());
    }

    @Test
    void replayOfAnOpenSessionUsesItsExistingUrlWithoutRecreatingIt() {
        UUID attempt = startFirst();
        when(provider.inspectCheckout(FIRST.reference(), client.getId(), MONTHLY, attempt))
                .thenReturn(new CheckoutSessionState(OPEN, FIRST.checkoutUrl()));
        ageAttempt(Duration.ofMinutes(32));
        assertThat(start(MONTHLY)).isEqualTo(FIRST);
        verify(provider, times(1)).createCheckoutSession(any(), any(), anyString(), anyString(), any());
        verify(provider, never()).expireCheckout(anyString());
    }

    @Test
    void unknownOutcomeCannotBeRepricedBeforeReconciliation() {
        when(provider.createCheckoutSession(any(), any(), anyString(), anyString(), any()))
                .thenThrow(new IllegalStateException("Uncertain"));
        assertThatIllegalStateException().isThrownBy(() -> start(MONTHLY));
        jdbc.update("update platform_checkout_attempts set unit_amount=1000 where user_id=?", client.getId());
        assertThatIllegalStateException().isThrownBy(() -> start(MONTHLY));
        verify(provider, times(1)).createCheckoutSession(any(), any(), anyString(), anyString(), any());
    }

    @Test
    void legacySessionsCanFinishButCannotBypassAnExistingReservation() {
        UUID attempt = startFirst();
        var current = verification(client, MONTHLY, attempt);
        var legacy = new PaymentSubscriptionVerification(true, "Stripe", current.customerId(), "sub_legacy",
                current.currentPeriodEnd(), "Verified", client.getId(), MONTHLY);
        assertThatIllegalStateException().isThrownBy(() -> checkout.activate("cs_legacy", legacy));
        assertThat(key()).isEqualTo(attempt);
        var other = newClient();
        var untracked = new PaymentSubscriptionVerification(true, "Stripe", "cus_old", "sub_old",
                current.currentPeriodEnd(), "Verified", other.getId(), YEARLY);
        assertThat(checkout.activate("cs_old", untracked).getProviderSubId()).isEqualTo("sub_old");
    }

    private User newClient() {
        String name = "checkout-" + UUID.randomUUID();
        var user = new User(name + "@example.invalid", "Checkout", "Fixture", name, "fixture-only");
        user.setEmailVerified(true);
        user.setPhoneVerified(true);
        User saved = users.saveAndFlush(user);
        fixtureIds.add(saved.getId());
        return saved;
    }

    private PaymentCheckoutSession start(PlatformPlan plan) {
        return checkout.start(client, plan, SUCCESS, CANCEL);
    }

    private UUID startFirst() {
        when(provider.createCheckoutSession(any(), eq(MONTHLY), anyString(), anyString(), any())).thenReturn(FIRST);
        assertThat(start(MONTHLY)).isEqualTo(FIRST);
        return key();
    }

    private static PaymentCheckoutSession session(String id) {
        return new PaymentCheckoutSession("Stripe", id, "https://checkout.example.invalid/" + id);
    }

    private PaymentSubscriptionVerification verification(User account, PlatformPlan plan, UUID key) {
        return new PaymentSubscriptionVerification(true, "Stripe", "cus_test_" + account.getId(), "sub_test_" + key,
                clock.instant().plus(30, ChronoUnit.DAYS), "Verified", account.getId(), plan, key.toString());
    }

    private UUID key() {
        return UUID.fromString(jdbc.queryForObject(
                "select attempt_key from platform_checkout_attempts where user_id = ?", String.class, client.getId()));
    }

    private String storedSession() {
        return jdbc.queryForObject(
                "select session_id from platform_checkout_attempts where user_id = ?", String.class, client.getId());
    }

    private void ageAttempt(Duration age) {
        assertThat(jdbc.update("update platform_checkout_attempts set created_at = ? where user_id = ?",
                clock.instant().minus(age), client.getId())).isEqualTo(1);
    }
}
