package com.kitchentable.recipe;

import com.kitchentable.recipe.RecipeService.SaveOutcome;
import com.kitchentable.recipe.RecipeViewModels.MyRecipeRow;
import com.kitchentable.settings.SettingsService;
import com.kitchentable.user.AppUserPrincipal;
import com.kitchentable.user.Role;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
public class MyRecipesController {

    private final RecipeService recipeService;
    private final SettingsService settingsService;

    public MyRecipesController(RecipeService recipeService, SettingsService settingsService) {
        this.recipeService = recipeService;
        this.settingsService = settingsService;
    }

    @GetMapping("/my")
    public String dashboard(@AuthenticationPrincipal AppUserPrincipal principal, Model model) {
        model.addAttribute("dashboard", recipeService.userDashboard(principal.getId()));
        return "my/dashboard";
    }

    @GetMapping("/my/recipes")
    public String myRecipes(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            Model model
    ) {
        Page<MyRecipeRow> recipes = recipeService.myRecipes(principal.getId(), page);
        model.addAttribute("recipes", recipes.getContent());
        model.addAttribute("pagination", PaginationView.of(recipes, "/my/recipes"));
        return "my/recipes";
    }

    @GetMapping("/recipes/new")
    public String newRecipeForm(Model model) {
        populateFormContext(model, false, null, List.of(), null);
        model.addAttribute("form", RecipeForm.empty());
        return "recipes/form";
    }

    @PostMapping("/recipes/new")
    public String createRecipe(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @Valid @ModelAttribute("form") RecipeForm form,
            BindingResult bindingResult,
            @RequestParam(value = "photos", required = false) List<MultipartFile> photos,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        SaveOutcome outcome = recipeService.create(form, photos, principal.getId(), bindingResult);
        if (bindingResult.hasErrors() || outcome.photoError() != null) {
            populateFormContext(model, false, null, List.of(), outcome.photoError());
            return "recipes/form";
        }
        redirectAttributes.addFlashAttribute("successMessage", outcome.message());
        return "redirect:/my/recipes";
    }

    @GetMapping("/recipes/{id}/edit")
    public String editRecipeForm(
            @PathVariable Long id,
            @AuthenticationPrincipal AppUserPrincipal principal,
            Model model
    ) {
        Recipe recipe = recipeService.loadOwnedForEdit(id, principal.getId());
        model.addAttribute("form", RecipeForm.fromRecipe(recipe));
        populateFormContext(
                model,
                true,
                recipe.getId(),
                recipeService.listPhotoViews(recipe.getId(), recipe.getTitle()),
                null
        );
        return "recipes/form";
    }

    @PostMapping("/recipes/{id}/edit")
    public String updateRecipe(
            @PathVariable Long id,
            @AuthenticationPrincipal AppUserPrincipal principal,
            @Valid @ModelAttribute("form") RecipeForm form,
            BindingResult bindingResult,
            @RequestParam(value = "removePhotoIds", required = false) List<Long> removePhotoIds,
            @RequestParam(value = "photos", required = false) List<MultipartFile> photos,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        SaveOutcome outcome = recipeService.edit(id, form, removePhotoIds, photos, principal.getId(), bindingResult);
        if (bindingResult.hasErrors() || outcome.photoError() != null) {
            Recipe loaded = outcome.recipe();
            populateFormContext(
                    model,
                    true,
                    id,
                    loaded == null ? List.of() : recipeService.listPhotoViews(loaded.getId(), loaded.getTitle()),
                    outcome.photoError()
            );
            return "recipes/form";
        }
        redirectAttributes.addFlashAttribute("successMessage", outcome.message());
        return "redirect:/my/recipes";
    }

    @PostMapping("/recipes/{id}/delete")
    public String deleteRecipe(
            @PathVariable Long id,
            @AuthenticationPrincipal AppUserPrincipal principal,
            RedirectAttributes redirectAttributes
    ) {
        boolean isAdmin = principal.getRole() == Role.ADMIN;
        String message = recipeService.delete(id, principal.getId(), isAdmin);
        redirectAttributes.addFlashAttribute("successMessage", message);
        return isAdmin ? "redirect:/admin/recipes" : "redirect:/my/recipes";
    }

    private void populateFormContext(
            Model model,
            boolean editing,
            Long recipeId,
            List<RecipeViewModels.PhotoView> existingPhotos,
            String photoError
    ) {
        model.addAttribute("editing", editing);
        model.addAttribute("recipeId", recipeId);
        model.addAttribute("existingPhotos", existingPhotos);
        model.addAttribute("photoError", photoError);
        model.addAttribute("categories", RecipeCategory.values());
        model.addAttribute("difficulties", RecipeDifficulty.values());
        model.addAttribute("maxPhotos", settingsService.current().recipesMaxPhotos());
    }
}
