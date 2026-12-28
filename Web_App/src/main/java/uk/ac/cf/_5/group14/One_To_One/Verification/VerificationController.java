package uk.ac.cf._5.group14.One_To_One.Verification;

import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import uk.ac.cf._5.group14.One_To_One.Explore.TrainerSelection;
import uk.ac.cf._5.group14.One_To_One.Users.AuthHelper;
import uk.ac.cf._5.group14.One_To_One.Users.Role;
import uk.ac.cf._5.group14.One_To_One.Users.User;
import uk.ac.cf._5.group14.One_To_One.Users.UserService;

import java.util.Locale;
import java.util.Optional;
import java.time.Instant;

@Controller
public class VerificationController {

    private static final String RETURN_PHONE_CODE = "phone-code";

    private final EmailVerificationService emailVerificationService;
    private final PhoneVerificationService phoneVerificationService;
    private final AuthHelper authHelper;
    private final UserService userService;
    private final MessageSource messageSource;

    @Autowired
    private TrainerSelection trainerSelection;

    public VerificationController(EmailVerificationService emailVerificationService,
                                  PhoneVerificationService phoneVerificationService,
                                  AuthHelper authHelper,
                                  UserService userService,
                                  MessageSource messageSource) {
        this.emailVerificationService = emailVerificationService;
        this.phoneVerificationService = phoneVerificationService;
        this.authHelper = authHelper;
        this.userService = userService;
        this.messageSource = messageSource;
    }

    @PostMapping("/client/trainers/{trainerId}/verify")
    public String verifyBeforeTrainerRequest(@PathVariable String trainerId, HttpSession session) {
        User client = authHelper.getAuthenticatedUser();
        if (client == null || client.getRole() != Role.CLIENT || !client.isEnabled()) {
            throw new org.springframework.security.access.AccessDeniedException("Client access required");
        }
        if (!trainerSelection.select(session, trainerId)) {
            return "redirect:" + TrainerSelection.UNAVAILABLE;
        }
        // Verification remains an explicit action on the account page.
        return "redirect:/profile";
    }

    @PostMapping("/verify/email/send")
    public String sendEmailVerification(HttpSession session,
                                        RedirectAttributes redirectAttributes,
                                        Locale locale) {
        User sessionUser = authHelper.getAuthenticatedUser();
        User user = sessionUser != null ? sessionUser : pendingEmailUser(session);
        if (user == null) {
            return "redirect:/login";
        }
        if (user.isEmailVerified()) {
            session.removeAttribute(EmailVerificationService.PENDING_EMAIL_SESSION);
            return sessionUser != null ? "redirect:/profile" : "redirect:/login";
        }

        long cooldown = emailVerificationService.getResendCooldownRemainingSeconds(user);
        if (cooldown > 0) {
            redirectAttributes.addFlashAttribute("verifyError",
                    messageSource.getMessage("verify.email.code.cooldown", new Object[]{cooldown}, locale));
        } else {
            boolean accepted = emailVerificationService.sendVerification(user);
            redirectAttributes.addFlashAttribute(accepted ? "verifySuccess" : "verifyError",
                    messageSource.getMessage(accepted ? "verify.email.sent.accepted" : "verify.email.delivery.unavailable", null, locale));
        }
        return "redirect:/verify/email/code";
    }

    @GetMapping("/verify/email")
    public String verifyEmail(@RequestParam("token") String token, Model model, Locale locale) {
        applyAuthLayout(model);
        Optional<String> error = emailVerificationService.verifyToken(token);
        if (error.isPresent()) {
            String key = mapEmailErrorKey(error.get());
            model.addAttribute("verificationError", messageSource.getMessage(key, null, locale));
        } else {
            model.addAttribute("verificationSuccess", messageSource.getMessage("verify.email.success", null, locale));
        }
        return "public-views/verify/email-confirm";
    }

    @GetMapping("/verify/email/code")
    public String showEmailCodePage(HttpSession session, Model model, Locale locale) {
        User sessionUser = authHelper.getAuthenticatedUser();
        User user = sessionUser != null ? sessionUser : pendingEmailUser(session);
        if (user == null && !model.containsAttribute("verificationSuccess")) {
            return "redirect:/login";
        }
        applyAuthLayout(model);
        if (user != null) {
            model.addAttribute("verifyEmail", user.getEmail());
            model.addAttribute("verifyLoginRole", loginRole(user));
            model.addAttribute("resendCooldownSeconds", emailVerificationService.getResendCooldownRemainingSeconds(user));
        }
        Object notice = session.getAttribute(EmailVerificationService.DELIVERY_NOTICE_SESSION);
        session.removeAttribute(EmailVerificationService.DELIVERY_NOTICE_SESSION);
        if ("verify.email.sent.accepted".equals(notice)) {
            model.addAttribute("verifySuccess", messageSource.getMessage("verify.email.sent.accepted", null, locale));
        } else if ("verify.email.delivery.unavailable".equals(notice)) {
            model.addAttribute("verifyError", messageSource.getMessage("verify.email.delivery.unavailable", null, locale));
        }
        return "public-views/verify/email-code";
    }

    @PostMapping("/verify/email/confirm")
    public String confirmEmailCode(@RequestParam("code") String code,
                                   HttpSession session,
                                   RedirectAttributes redirectAttributes,
                                   Locale locale) {
        User sessionUser = authHelper.getAuthenticatedUser();
        User user = sessionUser != null ? sessionUser : pendingEmailUser(session);
        if (user == null) {
            return "redirect:/login";
        }
        Optional<String> error = emailVerificationService.confirmCode(user, code);
        if (error.isPresent()) {
            redirectAttributes.addFlashAttribute("verificationError",
                    messageSource.getMessage(mapEmailCodeErrorKey(error.get()), null, locale));
        } else {
            session.removeAttribute(EmailVerificationService.PENDING_EMAIL_SESSION);
            if (sessionUser != null) {
                sessionUser.setEmailVerified(true);
                sessionUser.setEmailVerifiedAt(Instant.now());
            }
            redirectAttributes.addFlashAttribute("verifyLoginRole", loginRole(user));
            redirectAttributes.addFlashAttribute("verificationSuccess",
                    messageSource.getMessage("verify.email.success", null, locale));
            if (sessionUser != null) {
                return "redirect:" + trainerSelection.consume(session, sessionUser).orElse("/profile");
            }
        }
        return "redirect:/verify/email/code";
    }

    private String loginRole(User user) {
        if (Role.TRAINER.equals(user.getRole())) {
            return "trainer";
        }
        if (Role.GYM_ADMIN.equals(user.getRole())) {
            return "gym";
        }
        return "client";
    }

    private User pendingEmailUser(HttpSession session) {
        Object email = session.getAttribute(EmailVerificationService.PENDING_EMAIL_SESSION);
        return email instanceof String address ? userService.findByEmail(address) : null;
    }

    @PostMapping("/verify/phone/send")
    public String sendPhoneVerification(RedirectAttributes redirectAttributes, Locale locale) {
        User user = authHelper.getAuthenticatedUser();
        if (user == null) {
            return "redirect:/login";
        }

        if (user.isPhoneVerified()) {
            redirectAttributes.addFlashAttribute(
                    "verifySuccess",
                    messageSource.getMessage("verify.phone.already", null, locale)
            );
            return "redirect:/profile";
        }

        if (user.getPhoneNumber() == null || user.getPhoneNumber().isBlank()) {
            redirectAttributes.addFlashAttribute(
                    "verifyError",
                    messageSource.getMessage("verify.phone.missing", null, locale)
            );
            return "redirect:/profile";
        }
        boolean accepted;
        try {
            accepted = phoneVerificationService.sendCode(user);
        } catch (IllegalStateException ex) {
            redirectAttributes.addFlashAttribute("verifyError",
                    messageSource.getMessage("verify.phone.delivery.failed", null, locale));
            return "redirect:/profile";
        }
        redirectAttributes.addFlashAttribute(accepted ? "verifySuccess" : "verifyInfo",
                messageSource.getMessage(accepted ? "verify.phone.sent.accepted" : "verify.phone.delivery.console", null, locale));
        return "redirect:/verify/phone/code";
    }

    @GetMapping("/verify/phone/code")
    public String showPhoneCodePage(Model model) {
        if (authHelper.getAuthenticatedUser() == null) {
            return "redirect:/login";
        }
        applyAuthLayout(model);
        return "public-views/verify/phone-code";
    }

    @PostMapping("/verify/phone/confirm")
    public String confirmPhoneVerification(@RequestParam("code") String code,
                                           @RequestParam(name = "returnTo", required = false) String returnTo,
                                           HttpSession session,
                                           RedirectAttributes redirectAttributes,
                                           Locale locale) {
        User user = authHelper.getAuthenticatedUser();
        if (user == null) {
            return "redirect:/login";
        }
        Optional<String> error = phoneVerificationService.confirmCode(user, code);
        if (error.isPresent()) {
            String key = mapPhoneErrorKey(error.get());
            redirectAttributes.addFlashAttribute(
                    "verifyError",
                    messageSource.getMessage(key, null, locale)
            );
            return RETURN_PHONE_CODE.equals(returnTo) ? "redirect:/verify/phone/code" : "redirect:/profile";
        } else {
            user.setPhoneVerified(true);
            user.setPhoneVerifiedAt(Instant.now());
            redirectAttributes.addFlashAttribute(
                    "verifySuccess",
                    messageSource.getMessage("verify.phone.success", null, locale)
            );
        }
        return "redirect:" + trainerSelection.consume(session, user).orElse("/profile");
    }

    private void applyAuthLayout(Model model) {
        model.addAttribute("authPageLayout", true);
        model.addAttribute("compactTopContent", true);
        model.addAttribute("disableGlobalChatbot", true);
    }

    private String mapEmailErrorKey(String message) {
        if (message == null) {
            return "verify.email.error.generic";
        }
        return switch (message) {
            case "Invalid verification token." -> "verify.email.error.invalid";
            case "Verification token not found." -> "verify.email.error.notFound";
            case "Verification token already used." -> "verify.email.error.used";
            case "Verification token expired." -> "verify.email.error.expired";
            default -> "verify.email.error.generic";
        };
    }

    private String mapEmailCodeErrorKey(String message) {
        if (message == null) {
            return "verify.email.error.generic";
        }
        return switch (message) {
            case "User not found." -> "verify.email.error.generic";
            case "No verification code found. Please request a new code." -> "verify.email.code.error.missing";
            case "Verification code already used." -> "verify.email.error.used";
            case "Verification code expired. Please request a new code." -> "verify.email.error.expired";
            case "Too many attempts. Please request a new code." -> "verify.email.code.error.attempts";
            case "Invalid code. Please try again." -> "verify.email.code.error.invalid";
            default -> "verify.email.error.generic";
        };
    }

    private String mapPhoneErrorKey(String message) {
        if (message == null) {
            return "verify.phone.error.generic";
        }
        return switch (message) {
            case "User not found." -> "verify.phone.error.user";
            case "No verification code found. Please request a new code." -> "verify.phone.error.missing";
            case "Verification code already used." -> "verify.phone.error.used";
            case "Verification code expired. Please request a new code." -> "verify.phone.error.expired";
            case "Too many attempts. Please request a new code." -> "verify.phone.error.attempts";
            case "Invalid code. Please try again." -> "verify.phone.error.invalid";
            default -> "verify.phone.error.generic";
        };
    }
}
