package uk.ac.cf._5.group14.One_To_One.Payments;

import org.springframework.core.env.Environment;

/** Shared checks for Stripe API keys, webhook secrets and the local demo switch. */
public final class StripeConfiguration {
    private StripeConfiguration() {}

    public static boolean hasHostedCredential(String credential) {
        String value = credential == null ? "" : credential.trim();
        // 2bd is the staging placeholder documented in the Phase 4 manifest.
        return !value.isBlank() && !"false".equalsIgnoreCase(value) && !"2bd".equalsIgnoreCase(value);
    }

    public static boolean simulationEnabled(String secretKey, boolean simulationAllowed, Environment environment) {
        String value = secretKey == null ? "" : secretKey.trim();
        if (!simulationAllowed || !"false".equals(value) || environment == null) return false;
        String[] profiles = environment.getActiveProfiles();
        if (profiles.length == 0) return false;
        for (String profile : profiles) {
            if (!"local".equals(profile) && !"test".equals(profile)) return false;
        }
        return !environment.containsProperty("RENDER") && !environment.containsProperty("RENDER_INSTANCE_ID")
                && !environment.containsProperty("RENDER_SERVICE_ID") && !environment.containsProperty("RENDER_EXTERNAL_URL")
                && !environment.containsProperty("RENDER_EXTERNAL_HOSTNAME");
    }
}
