package uk.ac.cf._5.group14.One_To_One.Payments;

import uk.ac.cf._5.group14.One_To_One.PlatformBilling.PlatformPlan;

import java.math.BigDecimal;
import java.util.List;

/** GBP prices shared by the comparison, confirmation and provider checkout. */
public enum CheckoutPlanInfo {
    MONTHLY(PlatformPlan.MONTHLY, 1200L),
    YEARLY(PlatformPlan.YEARLY, 10800L);

    private final PlatformPlan plan;
    private final long unitAmount;

    CheckoutPlanInfo(PlatformPlan plan, long unitAmount) {
        this.plan = plan;
        this.unitAmount = unitAmount;
    }

    public static CheckoutPlanInfo forPlan(PlatformPlan plan) {
        return switch (plan) {
            case MONTHLY -> MONTHLY;
            case YEARLY -> YEARLY;
            case INFINITE -> throw new IllegalArgumentException("Lifetime access cannot be purchased.");
        };
    }

    public PlatformPlan getPlan() {
        return plan;
    }

    public long getUnitAmount() {
        return unitAmount;
    }

    public String getAmount() {
        return pounds(unitAmount);
    }

    public String getAnnualSaving() {
        return pounds(12 * MONTHLY.unitAmount - YEARLY.unitAmount);
    }

    public List<String> getBenefits() {
        return List.of("billing.premium.profile", "billing.premium.exercises", "billing.premium.followups");
    }

    private static String pounds(long pence) {
        return BigDecimal.valueOf(pence, 2).stripTrailingZeros().toPlainString();
    }
}
