package com.kitchentable.web;

import com.kitchentable.config.Messages;
import com.kitchentable.user.AccountService;
import com.kitchentable.user.RegistrationForm;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class AuthController {

    private final AccountService accountService;

    public AuthController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping("/")
    public String home() {
        return "redirect:/recipes";
    }

    @GetMapping("/login")
    public String loginForm(HttpServletRequest request, Model model) {
        if (request.getParameterMap().containsKey("error")) {
            model.addAttribute("loginError", Messages.LOGIN_INVALID);
        } else if (request.getParameterMap().containsKey("disabled")) {
            model.addAttribute("loginError", Messages.LOGIN_DISABLED);
        }
        if (request.getParameterMap().containsKey("logout")) {
            model.addAttribute("logoutMessage", Messages.LOGOUT_SUCCESS);
        }
        return "auth/login";
    }

    @GetMapping("/register")
    public String registerForm(Model model) {
        model.addAttribute("registrationOpen", accountService.isRegistrationOpen());
        model.addAttribute("form", RegistrationForm.empty());
        return "auth/register";
    }

    @PostMapping("/register")
    public String registerSubmit(
            @Valid @ModelAttribute("form") RegistrationForm form,
            BindingResult bindingResult,
            Model model,
            HttpServletResponse response,
            RedirectAttributes redirectAttributes
    ) {
        if (!accountService.isRegistrationOpen()) {
            response.setStatus(HttpStatus.FORBIDDEN.value());
            model.addAttribute("registrationOpen", false);
            model.addAttribute("errorMessage", Messages.REGISTRATION_CLOSED);
            return "auth/register";
        }
        accountService.register(form, bindingResult);
        if (bindingResult.hasErrors()) {
            model.addAttribute("registrationOpen", true);
            return "auth/register";
        }
        redirectAttributes.addFlashAttribute("successMessage", Messages.REGISTRATION_SUCCESS);
        return "redirect:/login";
    }
}
