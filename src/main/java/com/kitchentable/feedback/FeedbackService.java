package com.kitchentable.feedback;

import com.kitchentable.activity.ActivityService;
import com.kitchentable.activity.ActivityType;
import com.kitchentable.config.Messages;
import com.kitchentable.recipe.Recipe;
import com.kitchentable.recipe.RecipeRepository;
import com.kitchentable.recipe.RecipeStatus;
import com.kitchentable.settings.SettingsService;
import com.kitchentable.user.Role;
import com.kitchentable.user.User;
import com.kitchentable.user.UserRepository;
import com.kitchentable.web.ResourceNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

@Service
public class FeedbackService {

    private final RatingRepository ratingRepository;
    private final CommentRepository commentRepository;
    private final RecipeRepository recipeRepository;
    private final UserRepository userRepository;
    private final SettingsService settingsService;
    private final ActivityService activityService;
    private final Clock clock;

    public FeedbackService(
            RatingRepository ratingRepository,
            CommentRepository commentRepository,
            RecipeRepository recipeRepository,
            UserRepository userRepository,
            SettingsService settingsService,
            ActivityService activityService,
            Clock appClock
    ) {
        this.ratingRepository = ratingRepository;
        this.commentRepository = commentRepository;
        this.recipeRepository = recipeRepository;
        this.userRepository = userRepository;
        this.settingsService = settingsService;
        this.activityService = activityService;
        this.clock = appClock;
    }

    @Transactional
    public String rateRecipe(Long recipeId, int stars, Long actorId) {
        User actor = requireRegularUser(actorId);
        if (!settingsService.current().ratingsEnabled()) {
            throw new AccessDeniedException(Messages.RATINGS_DISABLED);
        }
        Recipe recipe = loadApprovedForFeedback(recipeId, actor);
        if (recipe.getAuthor().getId().equals(actor.getId())) {
            throw new AccessDeniedException(Messages.CANNOT_RATE_OWN_RECIPE);
        }
        if (stars < 1 || stars > 5) {
            throw new IllegalArgumentException("Rating must be between 1 and 5.");
        }

        Instant now = clock.instant();
        Optional<Rating> existingOpt = ratingRepository.findByUserIdAndRecipeId(actor.getId(), recipe.getId());
        if (existingOpt.isPresent()) {
            Rating existing = existingOpt.get();
            existing.setStars(stars);
            existing.setUpdatedAt(now);
            ratingRepository.save(existing);
            activityService.record(ActivityType.RATING_UPDATED, actor, recipe, "Updated rating to " + stars + "/5");
            return Messages.RATING_UPDATED;
        }

        Rating rating = new Rating();
        rating.setUser(actor);
        rating.setRecipe(recipe);
        rating.setStars(stars);
        rating.setCreatedAt(now);
        rating.setUpdatedAt(now);
        ratingRepository.save(rating);
        activityService.record(ActivityType.RATING_ADDED, actor, recipe, "Rated " + stars + "/5");
        return Messages.RATING_SAVED;
    }

    @Transactional
    public String addComment(Long recipeId, String rawBody, Long actorId) {
        User actor = requireRegularUser(actorId);
        if (!settingsService.current().commentsEnabled()) {
            throw new AccessDeniedException(Messages.COMMENTS_DISABLED);
        }
        Recipe recipe = loadApprovedForFeedback(recipeId, actor);

        String body = rawBody == null ? "" : rawBody.trim();
        if (body.isEmpty() || body.length() > 1000) {
            throw new IllegalArgumentException("Comment must be between 1 and 1000 characters.");
        }

        Comment comment = new Comment();
        comment.setUser(actor);
        comment.setRecipe(recipe);
        comment.setBody(body);
        comment.setCreatedAt(clock.instant());
        commentRepository.save(comment);

        activityService.record(ActivityType.COMMENT_ADDED, actor, recipe, "Posted a comment");
        return Messages.COMMENT_POSTED;
    }

    @Transactional
    public Long deleteComment(Long commentId, Long actorId) {
        User actor = userRepository.findById(actorId)
                .orElseThrow(() -> new AccessDeniedException("User account not found."));
        Comment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Comment not found."));
        Recipe recipe = comment.getRecipe();
        Long recipeId = recipe.getId();

        boolean isAdmin = actor.getRole() == Role.ADMIN;
        boolean isCommentAuthor = comment.getUser().getId().equals(actor.getId());
        if (!isAdmin && !isCommentAuthor) {
            throw new AccessDeniedException("You cannot delete someone else's comment.");
        }

        commentRepository.delete(comment);
        activityService.record(
                ActivityType.COMMENT_DELETED,
                actor,
                recipe,
                isAdmin && !isCommentAuthor ? "Deleted comment as admin" : "Deleted own comment"
        );
        return recipeId;
    }

    private User requireRegularUser(Long userId) {
        User actor = userRepository.findById(userId)
                .orElseThrow(() -> new AccessDeniedException("User account not found."));
        if (actor.getRole() != Role.USER) {
            throw new AccessDeniedException("Admins do not rate or comment on recipes.");
        }
        return actor;
    }

    private Recipe loadApprovedForFeedback(Long recipeId, User actor) {
        Recipe recipe = recipeRepository.findWithDetailsById(recipeId)
                .orElseThrow(() -> new ResourceNotFoundException("Recipe not found."));
        if (recipe.getStatus() != RecipeStatus.APPROVED) {
            if (!recipe.getAuthor().getId().equals(actor.getId())) {
                throw new ResourceNotFoundException("Recipe not found.");
            }
            throw new AccessDeniedException(Messages.FEEDBACK_ONLY_APPROVED);
        }
        return recipe;
    }
}
