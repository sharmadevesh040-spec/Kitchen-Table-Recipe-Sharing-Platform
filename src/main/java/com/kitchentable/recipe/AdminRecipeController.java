package com.kitchentable.recipe;

import com.kitchentable.recipe.AdminRecipeService.ModerationException;
import com.kitchentable.user.AppUserPrincipal;
import com.kitchentable.web.PaginationView;
import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.LinkedHashMap;
import java.util.Map;

@Controller
@RequestMapping("/admin/recipes")
public class AdminRecipeController {

    private final AdminRecipeService adminRecipeService;
    private final RecipeService recipeService;

    public AdminRecipeController(AdminRecipeService adminRecipeService, RecipeService recipeService) {
        this.adminRecipeService = adminRecipeService;
        this.recipeService = recipeService;
    }

    @GetMapping
    public String list(
            @RequestParam(defaultValue = "PENDING") String status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            Model model
    ) {
        RecipeStatus filterStatus = parseStatus(status);
        String activeStatusParam = filterStatus == null ? "ALL" : filterStatus.name();
        String cleanQ = (q == null || q.isBlank()) ? null : q.trim();

        Page<AdminRecipeRow> recipes = adminRecipeService.listRecipes(filterStatus, cleanQ, page);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("status", activeStatusParam);
        params.put("q", cleanQ);

        model.addAttribute("activeNav", "recipes");
        model.addAttribute("selectedStatus", activeStatusParam);
        model.addAttribute("q", cleanQ);
        model.addAttribute("recipes", recipes.getContent());
        model.addAttribute("pagination", PaginationView.of(recipes, "/admin/recipes", params));
        return "admin/recipes";
    }

    @PostMapping("/{id:[0-9]+}/approve")
    public String approve(
            @PathVariable Long id,
            @RequestParam(defaultValue = "PENDING") String status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @AuthenticationPrincipal AppUserPrincipal principal,
            RedirectAttributes redirectAttributes
    ) {
        try {
            String message = adminRecipeService.approve(id, principal.getId());
            redirectAttributes.addFlashAttribute("successMessage", message);
        } catch (ModerationException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return redirectBack(status, q, page, redirectAttributes);
    }

    @PostMapping("/{id:[0-9]+}/reject")
    public String reject(
            @PathVariable Long id,
            @RequestParam(required = false) String reason,
            @RequestParam(defaultValue = "PENDING") String status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @AuthenticationPrincipal AppUserPrincipal principal,
            RedirectAttributes redirectAttributes
    ) {
        try {
            String message = adminRecipeService.reject(id, reason, principal.getId());
            redirectAttributes.addFlashAttribute("successMessage", message);
        } catch (ModerationException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return redirectBack(status, q, page, redirectAttributes);
    }

    @PostMapping("/{id:[0-9]+}/delete")
    public String delete(
            @PathVariable Long id,
            @RequestParam(defaultValue = "PENDING") String status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @AuthenticationPrincipal AppUserPrincipal principal,
            RedirectAttributes redirectAttributes
    ) {
        String message = recipeService.delete(id, principal.getId(), true);
        redirectAttributes.addFlashAttribute("successMessage", message);
        return redirectBack(status, q, page, redirectAttributes);
    }

    private static RecipeStatus parseStatus(String raw) {
        if ("ALL".equalsIgnoreCase(raw)) {
            return null;
        }
        try {
            return RecipeStatus.valueOf(raw.toUpperCase());
        } catch (IllegalArgumentException ex) {
            return RecipeStatus.PENDING;
        }
    }

    private static String redirectBack(String status, String q, int page, RedirectAttributes redirectAttributes) {
        redirectAttributes.addAttribute("status", status);
        if (q != null && !q.isBlank()) {
            redirectAttributes.addAttribute("q", q.trim());
        }
        if (page > 0) {
            redirectAttributes.addAttribute("page", page);
        }
        return "redirect:/admin/recipes";
    }
}
