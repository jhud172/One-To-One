package uk.ac.cf._5.group14.One_To_One.Security;

import java.io.IOException;
import java.net.URI;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.RequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.stereotype.Component;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import uk.ac.cf._5.group14.One_To_One.Explore.TrainerSelection;
import uk.ac.cf._5.group14.One_To_One.Security.SocialAuth.SocialAuthAccountService;
import uk.ac.cf._5.group14.One_To_One.Users.User;
import uk.ac.cf._5.group14.One_To_One.Users.UserLookupService;

@Component
@Slf4j
public class CustomAuthenticationSuccessHandler extends SavedRequestAwareAuthenticationSuccessHandler {

    private final RequestCache requestCache = new HttpSessionRequestCache();

    public CustomAuthenticationSuccessHandler() {
        setRequestCache(requestCache);
        setDefaultTargetUrl("/");
    }

    @Autowired
    private UserLookupService userLookupService;

    @Autowired
    private TrainerSelection trainerSelection;

    @Autowired(required = false)
    private LoginAttemptService loginAttemptService;

    @Autowired(required = false)
    private SocialAuthAccountService socialAuthAccountService;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse response,
                                        Authentication authentication)
            throws IOException, ServletException {
        log.info("Authentication success for user {}", authentication.getName());

        if (loginAttemptService != null) {
            loginAttemptService.recordSuccess(request);
        }
        if (socialAuthAccountService != null) {
            socialAuthAccountService.clearRequestedRole(request);
        }

        String username = authentication.getName();
        User user = userLookupService.findByLoginIdentifier(username);

        var coachReview = trainerSelection.consume(request.getSession(false), user);
        if (coachReview.isPresent()) {
            requestCache.removeRequest(request, response);
            clearAuthenticationAttributes(request);
            getRedirectStrategy().sendRedirect(request, response, coachReview.get());
            return;
        }

        String next = request.getParameter("next");
        if (isSafeRedirect(next)) {
            clearAuthenticationAttributes(request);
            getRedirectStrategy().sendRedirect(request, response, next);
            return;
        }

        SavedRequest savedRequest = requestCache.getRequest(request, response);
        if (savedRequest != null) {
            String redirectUrl = savedRequest.getRedirectUrl();
            if (redirectUrl != null && isStaticAssetUrl(redirectUrl)) {
                requestCache.removeRequest(request, response);
                clearAuthenticationAttributes(request);
                getRedirectStrategy().sendRedirect(request, response, dashboardPath(user));
                return;
            }

            if (redirectUrl != null && isChatApiUrl(redirectUrl)) {
                requestCache.removeRequest(request, response);
                clearAuthenticationAttributes(request);
                getRedirectStrategy().sendRedirect(request, response, dashboardPath(user));
                return;
            }

            super.onAuthenticationSuccess(request, response, authentication);
            return;
        }

        clearAuthenticationAttributes(request);
        getRedirectStrategy().sendRedirect(request, response, dashboardPath(user));
    }

    private static String dashboardPath(User user) {
        if (user == null || user.getRole() == null) {
            return "/dashboard";
        }
        return switch (user.getRole()) {
            case TRAINER -> "/trainer/dashboard";
            case GYM_ADMIN -> "/gym/dashboard";
            case PLATFORM_ADMIN, SUPER_ADMIN -> "/admin/dashboard";
            default -> "/dashboard";
        };
    }

    private static boolean isSafeRedirect(String next) {
        if (next == null || next.isBlank()) {
            return false;
        }
        try {
            URI target = URI.create(next);
            String path = target.getPath();
            return !target.isAbsolute() && target.getRawAuthority() == null && !next.startsWith("//")
                    && path != null && path.startsWith("/") && !path.startsWith("//")
                    && !path.contains("\\") && path.chars().noneMatch(Character::isISOControl);
        } catch (IllegalArgumentException invalidPath) {
            return false;
        }
    }

    private static boolean isStaticAssetUrl(String redirectUrl) {
        String path = redirectUrl;
        try {
            URI uri = URI.create(redirectUrl);
            if (uri.getPath() != null) {
                path = uri.getPath();
            }
        } catch (IllegalArgumentException ignored) {
            // If it's not a valid URI, fall back to raw string checks.
        }

        if (path == null) {
            return false;
        }

        return path.startsWith("/js/")
                || path.startsWith("/css/")
                || path.startsWith("/img/")
                || path.startsWith("/models/one-to-one/")
                || path.startsWith("/static/")
                || path.startsWith("/webjars/")
                || path.equals("/favicon.ico");
    }

    private static boolean isChatApiUrl(String redirectUrl) {
        String path = redirectUrl;
        try {
            URI uri = URI.create(redirectUrl);
            if (uri.getPath() != null) {
                path = uri.getPath();
            }
        } catch (IllegalArgumentException ignored) {
            // If it's not a valid URI, fall back to raw string checks.
        }

        if (path == null) {
            return false;
        }

        return path.startsWith("/chat/history")
                || path.startsWith("/chat/api")
                || path.startsWith("/chat/clear");
    }
}
