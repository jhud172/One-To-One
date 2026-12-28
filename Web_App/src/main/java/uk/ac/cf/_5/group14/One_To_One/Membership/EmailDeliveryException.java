package uk.ac.cf._5.group14.One_To_One.Membership;

/** An account email could not be accepted for delivery. */
public class EmailDeliveryException extends RuntimeException {
    public EmailDeliveryException() {
        super("Account email was not accepted for delivery");
    }
}
