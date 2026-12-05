package com.kitchentable.recipe;

import com.kitchentable.activity.ActivityService;
import com.kitchentable.activity.ActivityType;
import com.kitchentable.activity.TimeFormatting;
import com.kitchentable.config.Messages;
import com.kitchentable.feedback.Comment;
import com.kitchentable.feedback.CommentRepository;
import com.kitchentable.feedback.Rating;
import com.kitchentable.feedback.RatingRepository;
import com.kitchentable.recipe.PhotoStorageService.InvalidPhotoException;
import com.kitchentable.recipe.PhotoStorageService.StoredPhoto;
import com.kitchentable.recipe.RecipeViewModels.MyRecipeRow;
import com.kitchentable.recipe.RecipeViewModels.PhotoView;
import com.kitchentable.recipe.RecipeViewModels.RecentFeedbackItem;
import com.kitchentable.recipe.RecipeViewModels.RejectedRecipeAttention;
import com.kitchentable.recipe.RecipeViewModels.UserDashboardView;
import com.kitchentable.settings.SettingsService;
import com.kitchentable.user.Role;
import com.kitchentable.user.User;
import com.kitchentable.user.UserRepository;
import com.kitchentable.web.ResourceNotFoundException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.BindingResult;
import org.springframework.web.multipart.MultipartFile;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class RecipeService {

    private final RecipeRepository recipeRepository;
    private final RecipePhotoRepository photoRepository;
    private final RatingRepository ratingRepository;
    private final CommentRepository commentRepository;
    private final UserRepository userRepository;
    private final SettingsService settingsService;
    private final PhotoStorageService photoStorageService;
    private final ActivityService activityService;
    private final ApplicationEventPublisher eventPublisher;
    private final TimeFormatting timeFormatting;
    private final Clock clock;

    public RecipeService(
            RecipeRepository recipeRepository,
            RecipePhotoRepository photoRepository,
            RatingRepository ratingRepository,
            CommentRepository commentRepository,
            UserRepository userRepository,
            SettingsService settingsService,
            PhotoStorageService photoStorageService,
            ActivityService activityService,
            ApplicationEventPublisher eventPublisher,
            TimeFormatting timeFormatting,
            Clock appClock
    ) {
        this.recipeRepository = recipeRepository;
        this.photoRepository = photoRepository;
        this.ratingRepository = ratingRepository;
        this.commentRepository = commentRepository;
        this.userRepository = userRepository;
        this.settingsService = settingsService;
        this.photoStorageService = photoStorageService;
        this.activityService = activityService;
        this.eventPublisher = eventPublisher;
        this.timeFormatting = timeFormatting;
        this.clock = appClock;
    }

    public record SaveOutcome(Recipe recipe, String message, String photoError) {
    }

    @Transactional
    public SaveOutcome create(
            RecipeForm form,
            List<MultipartFile> photos,
            Long authorId,
            BindingResult bindingResult
    ) {
        User author = requireRegularUser(authorId);
        validateLineCount(form.ingredients(), "ingredients", "Add at least 2 ingredients, one per line.", bindingResult);
        validateLineCount(form.instructions(), "instructions", "Add at least 2 instruction steps, one per line.", bindingResult);

        List<MultipartFile> nonEmptyPhotos = filterNonEmpty(photos);
        int maxPhotos = settingsService.current().recipesMaxPhotos();
        String photoError = null;
        if (nonEmptyPhotos.size() > maxPhotos) {
            photoError = Messages.tooManyPhotos(maxPhotos);
        }

        if (bindingResult.hasErrors() || photoError != null) {
            return new SaveOutcome(null, null, photoError);
        }

        List<StoredPhoto> storedPhotos;
        try {
            storedPhotos = photoStorageService.validateAndStore(nonEmptyPhotos);
        } catch (InvalidPhotoException ex) {
            return new SaveOutcome(null, null, ex.getMessage());
        }

        boolean autoApprove = settingsService.current().recipesAutoApprove();
        Instant now = clock.instant();

        Recipe recipe = new Recipe();
        applyFormFields(recipe, form);
        recipe.setAuthor(author);
        recipe.setCreatedAt(now);
        recipe.setUpdatedAt(now);
        recipe.setStatus(autoApprove ? RecipeStatus.APPROVED : RecipeStatus.PENDING);
        if (autoApprove) {
            recipe.setReviewedAt(now);
        }

        Recipe saved = recipeRepository.save(recipe);
        persistNewPhotos(saved, storedPhotos, 0);

        activityService.record(
                ActivityType.RECIPE_SUBMITTED,
                author,
                saved,
                "Submitted as " + saved.getStatus().getLabel().toLowerCase(Locale.ROOT)
        );

        String message = autoApprove ? Messages.RECIPE_SHARED_PUBLISHED : Messages.RECIPE_SHARED_PENDING;
        return new SaveOutcome(saved, message, null);
    }

    @Transactional(readOnly = true)
    public Recipe loadOwnedForEdit(Long recipeId, Long actorId) {
        User actor = requireRegularUser(actorId);
        Recipe recipe = recipeRepository.findWithDetailsById(recipeId)
                .orElseThrow(() -> new ResourceNotFoundException("Recipe not found."));
        if (!recipe.getAuthor().getId().equals(actor.getId())) {
            throw new AccessDeniedException("You can only edit your own recipes.");
        }
        return recipe;
    }

    @Transactional(readOnly = true)
    public List<PhotoView> listPhotoViews(Long recipeId, String recipeTitle) {
        return photoRepository.findByRecipeIdOrderByPositionAscIdAsc(recipeId).stream()
                .map(p -> new PhotoView(p.getId(), "/uploads/" + p.getStoredFileName(), recipeTitle, p.getOriginalName()))
                .toList();
    }

    @Transactional
    public SaveOutcome edit(
            Long recipeId,
            RecipeForm form,
            List<Long> removePhotoIds,
            List<MultipartFile> newPhotos,
            Long actorId,
            BindingResult bindingResult
    ) {
        Recipe recipe = loadOwnedForEdit(recipeId, actorId);
        validateLineCount(form.ingredients(), "ingredients", "Add at least 2 ingredients, one per line.", bindingResult);
        validateLineCount(form.instructions(), "instructions", "Add at least 2 instruction steps, one per line.", bindingResult);

        List<RecipePhoto> existingPhotos = photoRepository.findByRecipeIdOrderByPositionAscIdAsc(recipeId);
        Set<Long> removeSet = removePhotoIds == null ? Set.of() : new HashSet<>(removePhotoIds);

        List<RecipePhoto> keptPhotos = existingPhotos.stream()
                .filter(p -> !removeSet.contains(p.getId()))
                .toList();
        List<RecipePhoto> removedPhotos = existingPhotos.stream()
                .filter(p -> removeSet.contains(p.getId()))
                .toList();

        List<MultipartFile> nonEmptyNew = filterNonEmpty(newPhotos);
        int maxPhotos = settingsService.current().recipesMaxPhotos();
        String photoError = null;
        if (keptPhotos.size() + nonEmptyNew.size() > maxPhotos) {
            photoError = Messages.tooManyPhotos(maxPhotos);
        }

        if (bindingResult.hasErrors() || photoError != null) {
            return new SaveOutcome(recipe, null, photoError);
        }

        List<StoredPhoto> storedNew;
        try {
            storedNew = photoStorageService.validateAndStore(nonEmptyNew);
        } catch (InvalidPhotoException ex) {
            return new SaveOutcome(recipe, null, ex.getMessage());
        }

        if (!removedPhotos.isEmpty()) {
            List<String> filesToDelete = removedPhotos.stream()
                    .map(RecipePhoto::getStoredFileName)
                    .toList();
            photoRepository.deleteAllInBatch(removedPhotos);
            eventPublisher.publishEvent(new PhotoFilesDeleteEvent(filesToDelete));
        }

        int pos = 0;
        for (RecipePhoto kept : keptPhotos) {
            kept.setPosition(pos++);
        }
        photoRepository.saveAll(keptPhotos);
        persistNewPhotos(recipe, storedNew, pos);

        RecipeStatus previousStatus = recipe.getStatus();
        boolean autoApprove = settingsService.current().recipesAutoApprove();
        Instant now = clock.instant();

        applyFormFields(recipe, form);
        recipe.setUpdatedAt(now);

        String message;
        if (autoApprove) {
            recipe.setStatus(RecipeStatus.APPROVED);
            recipe.setRejectionReason(null);
            recipe.setReviewedAt(now);
            recipe.setReviewedBy(null);
            message = Messages.RECIPE_UPDATED_PUBLISHED;
        } else if (previousStatus == RecipeStatus.APPROVED || previousStatus == RecipeStatus.REJECTED) {
            recipe.setStatus(RecipeStatus.PENDING);
            recipe.setRejectionReason(null);
            recipe.setReviewedAt(null);
            recipe.setReviewedBy(null);
            message = Messages.RECIPE_UPDATED_REQUEUED;
        } else {
            recipe.setStatus(RecipeStatus.PENDING);
            message = Messages.RECIPE_UPDATED_PENDING;
        }

        Recipe saved = recipeRepository.save(recipe);
        activityService.record(
                ActivityType.RECIPE_EDITED,
                recipe.getAuthor(),
                saved,
                "Updated recipe (" + saved.getStatus().getLabel().toLowerCase(Locale.ROOT) + ")"
        );
        return new SaveOutcome(saved, message, null);
    }

    @Transactional
    public String delete(Long recipeId, Long actorId, boolean isAdmin) {
        User actor = userRepository.findById(actorId)
                .orElseThrow(() -> new AccessDeniedException("User account not found."));
        Recipe recipe = recipeRepository.findWithDetailsById(recipeId)
                .orElseThrow(() -> new ResourceNotFoundException("Recipe not found."));

        boolean isOwner = recipe.getAuthor().getId().equals(actor.getId());
        if (!isAdmin && !isOwner) {
            throw new AccessDeniedException("You do not have permission to delete this recipe.");
        }

        String title = recipe.getTitle();
        List<String> photoFiles = photoRepository.findByRecipeIdOrderByPositionAscIdAsc(recipeId).stream()
                .map(RecipePhoto::getStoredFileName)
                .toList();

        ratingRepository.deleteByRecipeId(recipeId);
        commentRepository.deleteByRecipeId(recipeId);
        photoRepository.deleteByRecipeId(recipeId);
        recipeRepository.delete(recipe);

        if (!photoFiles.isEmpty()) {
            eventPublisher.publishEvent(new PhotoFilesDeleteEvent(photoFiles));
        }
        activityService.record(
                ActivityType.RECIPE_DELETED,
                actor.getId(),
                actor.getName(),
                recipeId,
                title,
                isAdmin && !isOwner ? "Deleted by admin" : "Deleted by author"
        );
        return Messages.recipeDeleted(title);
    }

    @Transactional(readOnly = true)
    public Page<MyRecipeRow> myRecipes(Long authorId, int page) {
        requireRegularUser(authorId);
        int safePage = Math.max(0, page);
        Page<Recipe> recipes = recipeRepository.findByAuthorIdOrderByCreatedAtDescIdDesc(
                authorId,
                PageRequest.of(safePage, 10)
        );
        Map<Long, String> coverUrls = batchCoverUrls(recipes.getContent());
        return recipes.map(r -> new MyRecipeRow(
                r.getId(),
                r.getTitle(),
                r.getCategory().getLabel(),
                r.getStatus(),
                r.getStatus().getLabel(),
                statusCssClass(r.getStatus()),
                r.getRejectionReason(),
                coverUrls.get(r.getId()),
                r.getRatingCount(),
                r.getCommentCount(),
                timeFormatting.date(r.getCreatedAt())
        ));
    }

    @Transactional(readOnly = true)
    public UserDashboardView userDashboard(Long authorId) {
        requireRegularUser(authorId);

        long total = recipeRepository.countByAuthorId(authorId);
        long approved = recipeRepository.countByAuthorIdAndStatus(authorId, RecipeStatus.APPROVED);
        long pending = recipeRepository.countByAuthorIdAndStatus(authorId, RecipeStatus.PENDING);
        long rejected = recipeRepository.countByAuthorIdAndStatus(authorId, RecipeStatus.REJECTED);
        long ratingsReceived = ratingRepository.countByRecipeAuthorId(authorId);
        long commentsReceived = commentRepository.countByRecipeAuthorId(authorId);

        long approvedRatingCount = recipeRepository.countRatingsForAuthorByStatus(authorId, RecipeStatus.APPROVED);
        String avgDisplay = "No ratings yet";
        if (approvedRatingCount > 0) {
            Double avg = recipeRepository.findAverageRatingForAuthorByStatus(authorId, RecipeStatus.APPROVED);
            avgDisplay = String.format(Locale.US, "%.1f / 5", avg == null ? 0.0 : avg);
        }

        List<RejectedRecipeAttention> attention = recipeRepository
                .findByAuthorIdAndStatusOrderByUpdatedAtDesc(authorId, RecipeStatus.REJECTED)
                .stream()
                .map(r -> new RejectedRecipeAttention(
                        r.getId(),
                        r.getTitle(),
                        r.getRejectionReason(),
                        timeFormatting.date(r.getUpdatedAt())
                ))
                .toList();

        List<Rating> recentRatings = ratingRepository.findByRecipeAuthorIdOrderByUpdatedAtDesc(
                authorId, PageRequest.of(0, 10)
        );
        List<Comment> recentComments = commentRepository.findByRecipeAuthorIdOrderByCreatedAtDesc(
                authorId, PageRequest.of(0, 10)
        );

        List<RecentFeedbackItem> combined = new ArrayList<>();
        for (Rating rating : recentRatings) {
            combined.add(new RecentFeedbackItem(
                    "Rating",
                    rating.getUser().getName(),
                    rating.getRecipe().getId(),
                    rating.getRecipe().getTitle(),
                    rating.getStars() + " / 5 stars",
                    timeFormatting.dateTime(rating.getUpdatedAt()),
                    rating.getUpdatedAt()
            ));
        }
        for (Comment comment : recentComments) {
            String excerpt = comment.getBody().length() > 80
                    ? comment.getBody().substring(0, 80) + "..."
                    : comment.getBody();
            combined.add(new RecentFeedbackItem(
                    "Comment",
                    comment.getUser().getName(),
                    comment.getRecipe().getId(),
                    comment.getRecipe().getTitle(),
                    excerpt,
                    timeFormatting.dateTime(comment.getCreatedAt()),
                    comment.getCreatedAt()
            ));
        }
        combined.sort(Comparator.comparing(RecentFeedbackItem::timestamp).reversed());
        List<RecentFeedbackItem> top10 = combined.size() > 10 ? combined.subList(0, 10) : combined;

        return new UserDashboardView(
                total,
                approved,
                pending,
                rejected,
                ratingsReceived,
                commentsReceived,
                avgDisplay,
                attention,
                top10
        );
    }

    public Map<Long, String> batchCoverUrls(List<Recipe> recipes) {
        if (recipes == null || recipes.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = recipes.stream().map(Recipe::getId).toList();
        List<RecipePhoto> photos = photoRepository.findByRecipeIdInOrderByRecipeIdAscPositionAscIdAsc(ids);
        Map<Long, String> covers = new HashMap<>();
        for (RecipePhoto photo : photos) {
            covers.putIfAbsent(photo.getRecipe().getId(), "/uploads/" + photo.getStoredFileName());
        }
        return covers;
    }

    public static String statusCssClass(RecipeStatus status) {
        return switch (status) {
            case APPROVED -> "badge-approved";
            case PENDING -> "badge-pending";
            case REJECTED -> "badge-rejected";
        };
    }

    private User requireRegularUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AccessDeniedException("Account not found."));
        if (user.getRole() != Role.USER) {
            throw new AccessDeniedException("Only regular users can perform this action.");
        }
        return user;
    }

    private void applyFormFields(Recipe recipe, RecipeForm form) {
        recipe.setTitle(form.title().trim());
        recipe.setSummary(form.summary().trim());
        recipe.setCategory(form.category());
        recipe.setDifficulty(form.difficulty());
        recipe.setPrepMinutes(form.prepMinutes());
        recipe.setCookMinutes(form.cookMinutes());
        recipe.setServings(form.servings());
        recipe.setIngredientsText(normalizeLines(form.ingredients()));
        recipe.setInstructionsText(normalizeLines(form.instructions()));
    }

    private void persistNewPhotos(Recipe recipe, List<StoredPhoto> storedPhotos, int startPosition) {
        if (storedPhotos.isEmpty()) {
            return;
        }
        List<RecipePhoto> entities = new ArrayList<>();
        int pos = startPosition;
        for (StoredPhoto item : storedPhotos) {
            RecipePhoto photo = new RecipePhoto();
            photo.setRecipe(recipe);
            photo.setStoredFileName(item.storedFileName());
            photo.setOriginalName(item.originalName());
            photo.setContentType(item.contentType());
            photo.setSizeBytes(item.sizeBytes());
            photo.setPosition(pos++);
            entities.add(photo);
        }
        photoRepository.saveAll(entities);
    }

    private static List<MultipartFile> filterNonEmpty(List<MultipartFile> files) {
        if (files == null || files.isEmpty()) {
            return List.of();
        }
        return files.stream()
                .filter(f -> f != null && !f.isEmpty())
                .toList();
    }

    private static void validateLineCount(String raw, String field, String message, BindingResult bindingResult) {
        if (raw == null || raw.isBlank()) {
            return;
        }
        long count = Arrays.stream(raw.split("\\R"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .count();
        if (count < 2) {
            bindingResult.rejectValue(field, "minLines", message);
        }
    }

    private static String normalizeLines(String raw) {
        return Arrays.stream(raw.split("\\R"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .reduce((a, b) -> a + "\n" + b)
                .orElse("");
    }
}
