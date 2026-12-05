package com.kitchentable.recipe;

import com.kitchentable.feedback.CommentForm;
import com.kitchentable.recipe.RecipeDiscoveryViewModels.RecipeCardView;
import com.kitchentable.recipe.RecipeDiscoveryViewModels.RecipeDetailView;
import com.kitchentable.recipe.RecipeDiscoveryViewModels.RecipeSearchFilter;
import com.kitchentable.user.AppUserPrincipal;
import com.kitchentable.web.PaginationView;
import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.LinkedHashMap;
import java.util.Map;

@Controller
public class RecipeDiscoveryController {

    private final RecipeDiscoveryService discoveryService;

    public RecipeDiscoveryController(RecipeDiscoveryService discoveryService) {
        this.discoveryService = discoveryService;
    }

    @GetMapping("/recipes")
    public String listRecipes(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) RecipeCategory category,
            @RequestParam(required = false) RecipeDifficulty difficulty,
            @RequestParam(required = false) Integer maxMinutes,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "0") int page,
            Model model
    ) {
        String cleanQ = (q == null || q.isBlank()) ? null : q.trim();
        Integer cleanMinutes = (maxMinutes != null && maxMinutes > 0) ? maxMinutes : null;
        String cleanSort = switch (sort) {
            case "top", "discussed" -> sort;
            default -> "newest";
        };
        RecipeSearchFilter filter = new RecipeSearchFilter(cleanQ, category, difficulty, cleanMinutes, cleanSort);

        Page<RecipeCardView> cards = discoveryService.discover(filter, page);

        Map<String, Object> pageParams = new LinkedHashMap<>();
        pageParams.put("q", cleanQ);
        pageParams.put("category", category != null ? category.name() : null);
        pageParams.put("difficulty", difficulty != null ? difficulty.name() : null);
        pageParams.put("maxMinutes", cleanMinutes);
        if (!"newest".equals(cleanSort)) {
            pageParams.put("sort", cleanSort);
        }

        model.addAttribute("filter", filter);
        model.addAttribute("recipes", cards.getContent());
        model.addAttribute("pagination", PaginationView.of(cards, "/recipes", pageParams));
        model.addAttribute("categories", RecipeCategory.values());
        model.addAttribute("difficulties", RecipeDifficulty.values());
        return "recipes/list";
    }

    @GetMapping("/recipes/{id:[0-9]+}")
    public String recipeDetail(
            @PathVariable Long id,
            @AuthenticationPrincipal AppUserPrincipal viewer,
            Model model
    ) {
        RecipeDetailView detail = discoveryService.loadDetail(id, viewer);
        model.addAttribute("recipe", detail);
        if (!model.containsAttribute("commentForm")) {
            model.addAttribute("commentForm", CommentForm.empty());
        }
        return "recipes/detail";
    }
}
