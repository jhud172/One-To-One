package uk.ac.cf._5.group14.One_To_One.Payments;

public record PaymentCheckoutSession(String provider, String reference, String checkoutUrl, boolean activated) {
    public PaymentCheckoutSession(String provider, String reference, String checkoutUrl) {
        this(provider, reference, checkoutUrl, false);
    }
}
