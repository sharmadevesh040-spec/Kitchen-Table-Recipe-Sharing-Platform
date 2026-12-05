package com.kitchentable.recipe;

import com.kitchentable.activity.ActivityService;
import com.kitchentable.activity.ActivityType;
import com.kitchentable.activity.TimeFormatting;
import com.kitchentable.config.Messages;
import com.kitchentable.user.User;
import com.kitchentable.user.UserRepository;
import com.kitchentable.web.ResourceNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

@Service
public class AdminRecipeService {

    private final RecipeRepository recipeRepository;
    private final UserRepository userRepository;
    private final ActivityService activityService;
    private final TimeFormatting timeFormatting;
    private final Clock clock;

    public AdminRecipeService(
            RecipeRepository recipeRepository,
            UserRepository userRepository,
            ActivityService activityService,
            TimeFormatting timeFormatting,
            Clock appClock
    ) {
        this.recipeRepository = recipeRepository;
        this.userRepository = userRepository;
        this.activityService = activityService;
        this.timeFormatting = timeFormatting;
        this.clock = appClock;
    }

    @Transactional(readOnly = true)
    public Page<AdminRecipeRow> listRecipes(RecipeStatus status, String q, int page) {
        String pattern = RecipeSpecifications.escapeLikePattern(q);
        Page<Recipe> pageResult = recipeRepository.searchForAdmin(status, pattern, PageRequest.of(Math.max(0, page), 10));
        return pageResult.map(r -> new AdminRecipeRow(
                r.getId(),
                r.getTitle(),
                r.getAuthor().getName(),
                r.getCategory().getLabel(),
                timeFormatting.date(r.getCreatedAt()),
                r.getStatus(),
                r.getStatus().getLabel(),
                RecipeService.statusCssClass(r.getStatus()),
                r.getStatus() == RecipeStatus.PENDING || r.getStatus() == RecipeStatus.REJECTED,
                r.getStatus() == RecipeStatus.PENDING || r.getStatus() == RecipeStatus.APPROVED
        ));
    }

    @Transactional
    public String approve(Long recipeId, Long adminId) {
        Recipe recipe = recipeRepository.findWithDetailsById(recipeId)
                .orElseThrow(() -> new ResourceNotFoundException("Recipe not found."));
        if (recipe.getStatus() != RecipeStatus.PENDING && recipe.getStatus() != RecipeStatus.REJECTED) {
            throw new ModerationException(Messages.INVALID_STATUS_TRANSITION);
        }

        User admin = userRepository.findById(adminId).orElse(null);
        Instant now = clock.instant();
        recipe.setStatus(RecipeStatus.APPROVED);
        recipe.setRejectionReason(null);
        recipe.setReviewedAt(now);
        recipe.setReviewedBy(admin);
        recipe.setUpdatedAt(now);
        recipeRepository.save(recipe);

        activityService.record(ActivityType.RECIPE_APPROVED, admin, recipe, "Approved recipe");
        return Messages.recipeApproved(recipe.getTitle());
    }

    @Transactional
    public String reject(Long recipeId, String rawReason, Long adminId) {
        Recipe recipe = recipeRepository.findWithDetailsById(recipeId)
                .orElseThrow(() -> new ResourceNotFoundException("Recipe not found."));
        if (recipe.getStatus() != RecipeStatus.PENDING && recipe.getStatus() != RecipeStatus.APPROVED) {
            throw new ModerationException(Messages.INVALID_STATUS_TRANSITION);
        }
        String reason = rawReason == null ? "" : rawReason.trim();
        if (reason.length() < 5 || reason.length() > 500) {
            throw new ModerationException(Messages.REJECTION_REASON_REQUIRED);
        }

        User admin = userRepository.findById(adminId).orElse(null);
        Instant now = clock.instant();
        recipe.setStatus(RecipeStatus.REJECTED);
        recipe.setRejectionReason(reason);
        recipe.setReviewedAt(now);
        recipe.setReviewedBy(admin);
        recipe.setUpdatedAt(now);
        recipeRepository.save(recipe);

        activityService.record(ActivityType.RECIPE_REJECTED, admin, recipe, "Rejected: " + reason);
        return Messages.recipeRejected(recipe.getTitle());
    }

    public static class ModerationException extends RuntimeException {
        public ModerationException(String message) {
            super(message);
        }
    }
}
