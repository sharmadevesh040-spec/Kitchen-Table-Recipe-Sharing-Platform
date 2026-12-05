package com.kitchentable.web;

import com.kitchentable.user.AppUserPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class GlobalModelAdvice {

    public record SiteModel(String siteName) {
    }

    @ModelAttribute("site")
    public SiteModel siteModel() {
        return new SiteModel("Kitchen Table");
    }

    @ModelAttribute("currentUser")
    public AppUserPrincipal currentUser(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof AppUserPrincipal principal) {
            return principal;
        }
        return null;
    }
}
