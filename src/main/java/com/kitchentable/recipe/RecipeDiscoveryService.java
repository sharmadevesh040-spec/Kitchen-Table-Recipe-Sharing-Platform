package com.kitchentable.recipe;

import com.kitchentable.activity.TimeFormatting;
import com.kitchentable.feedback.Comment;
import com.kitchentable.feedback.CommentRepository;
import com.kitchentable.feedback.Rating;
import com.kitchentable.feedback.RatingRepository;
import com.kitchentable.recipe.RecipeDiscoveryViewModels.CommentView;
import com.kitchentable.recipe.RecipeDiscoveryViewModels.RecipeCardView;
import com.kitchentable.recipe.RecipeDiscoveryViewModels.RecipeDetailView;
import com.kitchentable.recipe.RecipeDiscoveryViewModels.RecipeSearchFilter;
import com.kitchentable.recipe.RecipeViewModels.PhotoView;
import com.kitchentable.settings.SettingsService;
import com.kitchentable.settings.SiteSettings;
import com.kitchentable.user.AppUserPrincipal;
import com.kitchentable.user.Role;
import com.kitchentable.web.ResourceNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class RecipeDiscoveryService {

    private final RecipeRepository recipeRepository;
    private final RecipePhotoRepository photoRepository;
    private final RatingRepository ratingRepository;
    private final CommentRepository commentRepository;
    private final RecipeService recipeService;
    private final SettingsService settingsService;
    private final TimeFormatting timeFormatting;

    public RecipeDiscoveryService(
            RecipeRepository recipeRepository,
            RecipePhotoRepository photoRepository,
            RatingRepository ratingRepository,
            CommentRepository commentRepository,
            RecipeService recipeService,
            SettingsService settingsService,
            TimeFormatting timeFormatting
    ) {
        this.recipeRepository = recipeRepository;
        this.photoRepository = photoRepository;
        this.ratingRepository = ratingRepository;
        this.commentRepository = commentRepository;
        this.recipeService = recipeService;
        this.settingsService = settingsService;
        this.timeFormatting = timeFormatting;
    }

    @Transactional(readOnly = true)
    public Page<RecipeCardView> discover(RecipeSearchFilter filter, int page) {
        int pageSize = settingsService.current().recipesPageSize();
        int safePage = Math.max(0, page);
        Sort sort = resolveSort(filter.sort());

        Specification<Recipe> spec = RecipeSpecifications.approvedWithFilter(
                filter.q(),
                filter.category(),
                filter.difficulty(),
                filter.maxMinutes()
        );
        Page<Recipe> results = recipeRepository.findAll(spec, PageRequest.of(safePage, pageSize, sort));
        Map<Long, String> covers = recipeService.batchCoverUrls(results.getContent());

        return results.map(r -> new RecipeCardView(
                r.getId(),
                r.getTitle(),
                r.getSummary(),
                r.getAuthor().getName(),
                r.getCategory().getLabel(),
                r.getDifficulty().getLabel(),
                r.getTotalMinutes(),
                r.getRatingCount() > 0 ? String.format(Locale.US, "%.1f", r.getAverageRating()) : "New",
                r.getRatingCount(),
                r.getCommentCount(),
                covers.get(r.getId())
        ));
    }

    @Transactional(readOnly = true)
    public RecipeDetailView loadDetail(Long recipeId, AppUserPrincipal viewer) {
        Recipe recipe = recipeRepository.findWithDetailsById(recipeId)
                .orElseThrow(() -> new ResourceNotFoundException("Recipe not found."));

        boolean isAdmin = viewer != null && viewer.getRole() == Role.ADMIN;
        boolean isRegularUser = viewer != null && viewer.getRole() == Role.USER;
        boolean isOwner = viewer != null && recipe.getAuthor().getId().equals(viewer.getId());
        boolean isApproved = recipe.getStatus() == RecipeStatus.APPROVED;

        if (!isApproved && !isOwner && !isAdmin) {
            throw new ResourceNotFoundException("Recipe not found.");
        }

        SiteSettings settings = settingsService.current();
        Integer userStars = null;
        if (isRegularUser && isApproved && !isOwner) {
            userStars = ratingRepository.findByUserIdAndRecipeId(viewer.getId(), recipe.getId())
                    .map(Rating::getStars)
                    .orElse(null);
        }

        List<PhotoView> photos = photoRepository.findByRecipeIdOrderByPositionAscIdAsc(recipe.getId()).stream()
                .map(p -> new PhotoView(p.getId(), "/uploads/" + p.getStoredFileName(), recipe.getTitle(), p.getOriginalName()))
                .toList();

        List<Comment> commentEntities = commentRepository.findByRecipeIdOrderByCreatedAtDescIdDesc(recipe.getId());
        List<CommentView> comments = commentEntities.stream()
                .map(c -> new CommentView(
                        c.getId(),
                        c.getUser().getName(),
                        c.getBody(),
                        timeFormatting.dateTime(c.getCreatedAt()),
                        isAdmin || (viewer != null && c.getUser().getId().equals(viewer.getId()))
                ))
                .toList();

        boolean canRate = isRegularUser && isApproved && !isOwner && settings.ratingsEnabled();
        boolean showOwnNote = isRegularUser && isApproved && isOwner;
        boolean canComment = isRegularUser && isApproved && settings.commentsEnabled();

        String avgLabel = recipe.getRatingCount() > 0
                ? String.format(Locale.US, "%.1f / 5 (%d %s)",
                recipe.getAverageRating(),
                recipe.getRatingCount(),
                recipe.getRatingCount() == 1 ? "rating" : "ratings")
                : "No ratings yet";

        return new RecipeDetailView(
                recipe.getId(),
                recipe.getTitle(),
                recipe.getSummary(),
                recipe.getCategory().getLabel(),
                recipe.getDifficulty().getLabel(),
                recipe.getPrepMinutes(),
                recipe.getCookMinutes(),
                recipe.getTotalMinutes(),
                recipe.getServings(),
                recipe.getAuthor().getName(),
                recipe.getStatus(),
                recipe.getStatus().getLabel(),
                RecipeService.statusCssClass(recipe.getStatus()),
                recipe.getRejectionReason(),
                isOwner || isAdmin,
                isAdmin,
                "/admin/recipes?status=" + recipe.getStatus().name(),
                isAdmin || isOwner,
                isRegularUser,
                isOwner,
                isApproved,
                settings.ratingsEnabled(),
                settings.commentsEnabled(),
                canRate,
                showOwnNote,
                canComment,
                userStars,
                avgLabel,
                recipe.getRatingCount(),
                recipe.getCommentCount(),
                recipe.getIngredients(),
                recipe.getInstructions(),
                photos,
                comments
        );
    }

    private static Sort resolveSort(String sort) {
        if ("top".equalsIgnoreCase(sort)) {
            return Sort.by(
                    Sort.Order.desc("averageRating"),
                    Sort.Order.desc("ratingCount"),
                    Sort.Order.desc("createdAt"),
                    Sort.Order.desc("id")
            );
        }
        if ("discussed".equalsIgnoreCase(sort)) {
            return Sort.by(
                    Sort.Order.desc("commentCount"),
                    Sort.Order.desc("createdAt"),
                    Sort.Order.desc("id")
            );
        }
        return Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
    }
}
