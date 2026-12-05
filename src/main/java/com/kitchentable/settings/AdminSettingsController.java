package com.kitchentable.settings;

import com.kitchentable.config.Messages;
import com.kitchentable.user.AppUserPrincipal;
import com.kitchentable.user.User;
import com.kitchentable.user.UserRepository;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/settings")
public class AdminSettingsController {

    private final SettingsService settingsService;
    private final UserRepository userRepository;

    public AdminSettingsController(SettingsService settingsService, UserRepository userRepository) {
        this.settingsService = settingsService;
        this.userRepository = userRepository;
    }

    @GetMapping
    public String settingsForm(Model model) {
        model.addAttribute("activeNav", "settings");
        model.addAttribute("form", settingsService.current().toForm());
        return "admin/settings";
    }

    @PostMapping
    public String saveSettings(
            @Valid @ModelAttribute("form") SettingsForm form,
            BindingResult bindingResult,
            @AuthenticationPrincipal AppUserPrincipal principal,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("activeNav", "settings");
            return "admin/settings";
        }
        User actor = userRepository.findById(principal.getId()).orElse(null);
        settingsService.update(form, actor);
        redirectAttributes.addFlashAttribute("successMessage", Messages.SETTINGS_UPDATED);
        return "redirect:/admin/settings";
    }
}
