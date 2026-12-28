package uk.ac.cf._5.group14.One_To_One.PlatformBilling;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import uk.ac.cf._5.group14.One_To_One.Payments.PaymentProviderService;
import uk.ac.cf._5.group14.One_To_One.Payments.PaymentSubscriptionUpdate;
import uk.ac.cf._5.group14.One_To_One.Users.AuthHelper;
import uk.ac.cf._5.group14.One_To_One.Users.Role;
import uk.ac.cf._5.group14.One_To_One.Users.User;

import java.time.Instant;

@Controller
public class PlatformSubscriptionController {

    private final AuthHelper authHelper;
    private final PlatformSubscriptionService subscriptionService;
    private final PaymentProviderService paymentProviderService;

    public PlatformSubscriptionController(AuthHelper authHelper,
                                          PlatformSubscriptionService subscriptionService,
                                          PaymentProviderService paymentProviderService) {
        this.authHelper = authHelper;
        this.subscriptionService = subscriptionService;
        this.paymentProviderService = paymentProviderService;
    }

    @PostMapping("/profile/subscription/cancel")
    public String toggleCancel(@RequestParam("cancelAtPeriodEnd") boolean cancelAtPeriodEnd,
                               RedirectAttributes redirectAttributes) {
        User user = authHelper.getAuthenticatedUser();
        String destination = user != null && user.getRole() != null && user.getRole() != Role.CLIENT
                ? "redirect:/pricing" : "redirect:/profile";
        if (user != null) {
            try {
                PlatformSubscription subscription = subscriptionService.findByUserId(user.getId()).orElse(null);
                if (subscription == null || subscription.getPlan() == PlatformPlan.INFINITE
                        || subscription.getStatus() == PlatformSubscriptionStatus.PAST_DUE
                        || subscription.canStartCheckout(Instant.now())) {
                    redirectAttributes.addFlashAttribute("subscriptionError", "No active subscription was found.");
                    return destination;
                }

                String providerSubId = subscription.getProviderSubId();
                boolean localSubscription = providerSubId == null || providerSubId.isBlank() || providerSubId.startsWith("sim-");
                if (localSubscription != paymentProviderService.isSimulationMode()) {
                    redirectAttributes.addFlashAttribute("subscriptionError",
                            "This subscription cannot be updated here. Contact support to check your renewal details.");
                    return destination;
                }
                Instant confirmedPeriodEnd = null;
                if (!localSubscription) {
                    PaymentSubscriptionUpdate update =
                            paymentProviderService.updateSubscriptionCancellation(providerSubId, cancelAtPeriodEnd);
                    if (!update.successful()) {
                        redirectAttributes.addFlashAttribute("subscriptionError", update.message());
                        return destination;
                    }
                    if (update.cancelAtPeriodEnd() != cancelAtPeriodEnd) {
                        redirectAttributes.addFlashAttribute("subscriptionError", "The provider could not confirm this renewal change.");
                        return destination;
                    }
                    confirmedPeriodEnd = update.currentPeriodEnd();
                }
                if (subscriptionService.updateCancelAtPeriodEnd(user.getId(), providerSubId,
                        cancelAtPeriodEnd, confirmedPeriodEnd).isEmpty()) {
                    redirectAttributes.addFlashAttribute("subscriptionError",
                            "Your subscription changed while we processed this request. Check your current renewal details.");
                    return destination;
                }
                redirectAttributes.addFlashAttribute("subscriptionUpdated", true);
            } catch (RuntimeException ex) {
                redirectAttributes.addFlashAttribute(
                        "subscriptionError",
                        "Subscription could not be updated with the payment provider.");
            }
        }
        return destination;
    }

    @PostMapping("/profile/subscription/plan")
    public String updatePlan(@RequestParam("plan") PlatformPlan plan,
                             RedirectAttributes redirectAttributes) {
        // Preserve the old form destination without granting access or changing provider terms.
        redirectAttributes.addFlashAttribute("pricingError",
                "To change billing periods, cancel renewal in your profile and choose a plan when your current period ends.");
        return "redirect:/pricing";
    }
}
