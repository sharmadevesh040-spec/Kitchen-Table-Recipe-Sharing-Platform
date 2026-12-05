package com.kitchentable.user;

import com.kitchentable.user.AdminUserService.UserGuardException;
import com.kitchentable.web.PaginationView;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.LinkedHashMap;
import java.util.Map;

@Controller
@RequestMapping("/admin/users")
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @GetMapping
    public String list(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @AuthenticationPrincipal AppUserPrincipal principal,
            Model model
    ) {
        String cleanQ = (q == null || q.isBlank()) ? null : q.trim();
        Page<AdminUserView> users = adminUserService.listUsers(cleanQ, page, principal.getId());

        Map<String, Object> params = new LinkedHashMap<>();
        params.put("q", cleanQ);

        model.addAttribute("activeNav", "users");
        model.addAttribute("q", cleanQ);
        model.addAttribute("users", users.getContent());
        model.addAttribute("pagination", PaginationView.of(users, "/admin/users", params));
        return "admin/users";
    }

    @GetMapping("/new")
    public String createForm(Model model) {
        model.addAttribute("activeNav", "users");
        model.addAttribute("form", AdminUserCreateForm.empty());
        model.addAttribute("roles", Role.values());
        return "admin/user-create";
    }

    @PostMapping("/new")
    public String createSubmit(
            @Valid @ModelAttribute("form") AdminUserCreateForm form,
            BindingResult bindingResult,
            @AuthenticationPrincipal AppUserPrincipal principal,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        String message = adminUserService.createUser(form, principal.getId(), bindingResult);
        if (bindingResult.hasErrors()) {
            model.addAttribute("activeNav", "users");
            model.addAttribute("roles", Role.values());
            return "admin/user-create";
        }
        redirectAttributes.addFlashAttribute("successMessage", message);
        return "redirect:/admin/users";
    }

    @GetMapping("/{id:[0-9]+}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        User target = adminUserService.loadUser(id);
        model.addAttribute("activeNav", "users");
        model.addAttribute("userId", id);
        model.addAttribute("form", AdminUserEditForm.fromUser(target));
        model.addAttribute("roles", Role.values());
        return "admin/user-edit";
    }

    @PostMapping("/{id:[0-9]+}/edit")
    public String editSubmit(
            @PathVariable Long id,
            @Valid @ModelAttribute("form") AdminUserEditForm form,
            BindingResult bindingResult,
            @AuthenticationPrincipal AppUserPrincipal principal,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        String message = adminUserService.updateUser(id, form, principal.getId(), bindingResult);
        if (bindingResult.hasErrors()) {
            model.addAttribute("activeNav", "users");
            model.addAttribute("userId", id);
            model.addAttribute("roles", Role.values());
            return "admin/user-edit";
        }
        redirectAttributes.addFlashAttribute("successMessage", message);
        return "redirect:/admin/users";
    }

    @PostMapping("/{id:[0-9]+}/delete")
    public String delete(
            @PathVariable Long id,
            @AuthenticationPrincipal AppUserPrincipal principal,
            RedirectAttributes redirectAttributes
    ) {
        try {
            String message = adminUserService.deleteUser(id, principal.getId());
            redirectAttributes.addFlashAttribute("successMessage", message);
        } catch (UserGuardException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/users";
    }
}
