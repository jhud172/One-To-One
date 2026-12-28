package uk.ac.cf._5.group14.One_To_One.Payments;

import java.time.Instant;
import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformSubscriptionStatus;

/** Current provider state, read after a signed event. Event delivery order is not authoritative. */
public record PaymentSubscriptionState(PlatformSubscriptionStatus status, Instant periodEnd) {}
