package com.kitchentable.web;

import com.kitchentable.settings.SettingsService;
import com.kitchentable.settings.SiteSettings;
import com.kitchentable.user.AppUserPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class GlobalModelAdvice {

    public record SiteModel(String siteName) {
    }

    private final SettingsService settingsService;

    public GlobalModelAdvice(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @ModelAttribute("site")
    public SiteModel siteModel() {
        SiteSettings current = settingsService.current();
        return new SiteModel(current.siteName());
    }

    @ModelAttribute("currentUser")
    public AppUserPrincipal currentUser(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof AppUserPrincipal principal) {
            return principal;
        }
        return null;
    }
}
