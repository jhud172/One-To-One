package uk.ac.cf._5.group14.One_To_One.Payments;

/** A completed session still requires separate payment verification before granting access. */
public record CheckoutSessionState(Status status, String checkoutUrl) {
    public enum Status {
        OPEN,
        COMPLETE,
        EXPIRED
    }
}
