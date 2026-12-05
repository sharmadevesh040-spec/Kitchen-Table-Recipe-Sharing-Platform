package com.kitchentable.feedback;

import com.kitchentable.config.Messages;
import com.kitchentable.recipe.RecipeDiscoveryService;
import com.kitchentable.user.AppUserPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class FeedbackController {

    private final FeedbackService feedbackService;
    private final RecipeDiscoveryService discoveryService;

    public FeedbackController(FeedbackService feedbackService, RecipeDiscoveryService discoveryService) {
        this.feedbackService = feedbackService;
        this.discoveryService = discoveryService;
    }

    @PostMapping("/recipes/{id:[0-9]+}/rate")
    public String rateRecipe(
            @PathVariable Long id,
            @RequestParam(required = false) Integer stars,
            @AuthenticationPrincipal AppUserPrincipal principal,
            RedirectAttributes redirectAttributes
    ) {
        if (stars == null || stars < 1 || stars > 5) {
            redirectAttributes.addFlashAttribute("errorMessage", "Please choose a rating from 1 to 5 stars.");
            return "redirect:/recipes/" + id;
        }
        String message = feedbackService.rateRecipe(id, stars, principal.getId());
        redirectAttributes.addFlashAttribute("successMessage", message);
        return "redirect:/recipes/" + id;
    }

    @PostMapping("/recipes/{id:[0-9]+}/comments")
    public String addComment(
            @PathVariable Long id,
            @Valid @ModelAttribute("commentForm") CommentForm commentForm,
            BindingResult bindingResult,
            @AuthenticationPrincipal AppUserPrincipal principal,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("recipe", discoveryService.loadDetail(id, principal));
            return "recipes/detail";
        }
        String message = feedbackService.addComment(id, commentForm.body(), principal.getId());
        redirectAttributes.addFlashAttribute("successMessage", message);
        return "redirect:/recipes/" + id;
    }

    @PostMapping("/comments/{id:[0-9]+}/delete")
    public String deleteComment(
            @PathVariable Long id,
            @AuthenticationPrincipal AppUserPrincipal principal,
            RedirectAttributes redirectAttributes
    ) {
        Long recipeId = feedbackService.deleteComment(id, principal.getId());
        redirectAttributes.addFlashAttribute("successMessage", Messages.COMMENT_DELETED);
        return "redirect:/recipes/" + recipeId;
    }
}
