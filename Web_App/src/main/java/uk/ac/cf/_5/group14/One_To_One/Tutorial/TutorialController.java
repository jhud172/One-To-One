package uk.ac.cf._5.group14.One_To_One.Tutorial;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import uk.ac.cf._5.group14.One_To_One.Security.SecurityUtils;

@Controller
@RequestMapping("/tutorial")
public class TutorialController {

    // Bookmarks and forms from older clients still land on the correct dashboard.
    @GetMapping
    public String legacyTour(Authentication authentication) {
        return authentication == null ? "redirect:/login" : "redirect:" + dashboardPath(authentication);
    }

    @PostMapping("/complete")
    public String legacyCompletion(Authentication authentication) {
        return legacyTour(authentication);
    }

    private String dashboardPath(Authentication authentication) {
        if (SecurityUtils.hasRole(authentication, "PLATFORM_ADMIN")
                || SecurityUtils.hasRole(authentication, "SUPER_ADMIN")) {
            return "/admin/dashboard";
        }
        if (SecurityUtils.hasRole(authentication, "GYM_ADMIN")) {
            return "/gym/dashboard";
        }
        if (SecurityUtils.hasRole(authentication, "TRAINER")) {
            return "/trainer/dashboard";
        }
        return "/dashboard";
    }
}
