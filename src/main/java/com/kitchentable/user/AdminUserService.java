package com.kitchentable.user;

import com.kitchentable.activity.ActivityService;
import com.kitchentable.activity.ActivityType;
import com.kitchentable.activity.TimeFormatting;
import com.kitchentable.config.Messages;
import com.kitchentable.feedback.CommentRepository;
import com.kitchentable.feedback.RatingRepository;
import com.kitchentable.recipe.PhotoFilesDeleteEvent;
import com.kitchentable.recipe.Recipe;
import com.kitchentable.recipe.RecipePhoto;
import com.kitchentable.recipe.RecipePhotoRepository;
import com.kitchentable.recipe.RecipeRepository;
import com.kitchentable.recipe.RecipeSpecifications;
import com.kitchentable.web.ResourceNotFoundException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.BindingResult;

import java.util.List;
import java.util.Locale;

@Service
public class AdminUserService {

    private final UserRepository userRepository;
    private final RecipeRepository recipeRepository;
    private final RecipePhotoRepository photoRepository;
    private final RatingRepository ratingRepository;
    private final CommentRepository commentRepository;
    private final PasswordEncoder passwordEncoder;
    private final ActivityService activityService;
    private final ApplicationEventPublisher eventPublisher;
    private final TimeFormatting timeFormatting;

    public AdminUserService(
            UserRepository userRepository,
            RecipeRepository recipeRepository,
            RecipePhotoRepository photoRepository,
            RatingRepository ratingRepository,
            CommentRepository commentRepository,
            PasswordEncoder passwordEncoder,
            ActivityService activityService,
            ApplicationEventPublisher eventPublisher,
            TimeFormatting timeFormatting
    ) {
        this.userRepository = userRepository;
        this.recipeRepository = recipeRepository;
        this.photoRepository = photoRepository;
        this.ratingRepository = ratingRepository;
        this.commentRepository = commentRepository;
        this.passwordEncoder = passwordEncoder;
        this.activityService = activityService;
        this.eventPublisher = eventPublisher;
        this.timeFormatting = timeFormatting;
    }

    @Transactional(readOnly = true)
    public Page<AdminUserView> listUsers(String q, int page, Long currentAdminId) {
        String pattern = RecipeSpecifications.escapeLikePattern(q);
        Page<AdminUserSummary> pageResult = userRepository.searchSummaries(pattern, PageRequest.of(Math.max(0, page), 10));
        return pageResult.map(u -> new AdminUserView(
                u.id(),
                u.name(),
                u.email(),
                u.role(),
                u.role().getLabel(),
                u.enabled(),
                u.enabled() ? "Enabled" : "Disabled",
                timeFormatting.date(u.createdAt()),
                u.recipeCount(),
                u.id().equals(currentAdminId)
        ));
    }

    @Transactional(readOnly = true)
    public User loadUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
    }

    @Transactional
    public String createUser(AdminUserCreateForm form, Long actorId, BindingResult bindingResult) {
        String normalizedEmail = form.email() == null ? "" : form.email().trim().toLowerCase(Locale.ROOT);
        if (!normalizedEmail.isEmpty() && userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            bindingResult.rejectValue("email", "duplicate", Messages.EMAIL_ALREADY_IN_USE);
        }
        if (bindingResult.hasErrors()) {
            return null;
        }

        User user = new User();
        user.setName(form.name().trim());
        user.setEmail(normalizedEmail);
        user.setRole(form.role());
        user.setPasswordHash(passwordEncoder.encode(form.password()));
        user.setEnabled(form.isEnabledFlag());
        User saved = userRepository.save(user);

        User actor = userRepository.findById(actorId).orElse(null);
        activityService.record(
                ActivityType.ADMIN_USER_CREATED,
                actor,
                null,
                "Created " + saved.getRole().name() + " user " + saved.getName()
        );
        return Messages.userCreated(saved.getName());
    }

    @Transactional
    public String updateUser(Long id, AdminUserEditForm form, Long actorId, BindingResult bindingResult) {
        User target = loadUser(id);
        String normalizedEmail = form.email() == null ? "" : form.email().trim().toLowerCase(Locale.ROOT);
        if (!normalizedEmail.isEmpty() && userRepository.existsByEmailIgnoreCaseAndIdNot(normalizedEmail, id)) {
            bindingResult.rejectValue("email", "duplicate", Messages.EMAIL_ALREADY_IN_USE);
        }

        String rawPassword = form.password();
        if (rawPassword != null && !rawPassword.isEmpty() && (rawPassword.length() < 8 || rawPassword.length() > 72)) {
            bindingResult.rejectValue("password", "size", "Password must be between 8 and 72 characters.");
        }

        boolean wasEnabledAdmin = target.getRole() == Role.ADMIN && target.isEnabled();
        boolean staysEnabledAdmin = form.role() == Role.ADMIN && form.isEnabledFlag();
        if (wasEnabledAdmin && !staysEnabledAdmin && userRepository.countByRoleAndEnabledTrue(Role.ADMIN) <= 1) {
            bindingResult.reject("lastAdmin", Messages.LAST_ADMIN_GUARD);
        }

        if (bindingResult.hasErrors()) {
            return null;
        }

        target.setName(form.name().trim());
        target.setEmail(normalizedEmail);
        target.setRole(form.role());
        target.setEnabled(form.isEnabledFlag());
        if (rawPassword != null && !rawPassword.isEmpty()) {
            target.setPasswordHash(passwordEncoder.encode(rawPassword));
        }
        User saved = userRepository.save(target);

        User actor = userRepository.findById(actorId).orElse(null);
        activityService.record(
                ActivityType.ADMIN_USER_UPDATED,
                actor,
                null,
                "Updated user " + saved.getName()
        );
        return Messages.userUpdated(saved.getName());
    }

    @Transactional
    public String deleteUser(Long id, Long actorId) {
        if (id.equals(actorId)) {
            throw new UserGuardException(Messages.SELF_DELETE_FORBIDDEN);
        }
        User target = loadUser(id);
        if (target.getRole() == Role.ADMIN
                && target.isEnabled()
                && userRepository.countByRoleAndEnabledTrue(Role.ADMIN) <= 1) {
            throw new UserGuardException(Messages.LAST_ADMIN_GUARD);
        }

        String targetName = target.getName();
        List<Recipe> authored = recipeRepository.findByAuthorId(id);
        int recipeCount = authored.size();
        List<String> photoFiles = photoRepository.findByRecipeAuthorId(id).stream()
                .map(RecipePhoto::getStoredFileName)
                .toList();

        recipeRepository.clearReviewedByUserId(id);
        ratingRepository.deleteByRecipeAuthorId(id);
        ratingRepository.deleteByUserId(id);
        commentRepository.deleteByRecipeAuthorId(id);
        commentRepository.deleteByUserId(id);
        for (Recipe recipe : authored) {
            photoRepository.deleteByRecipeId(recipe.getId());
        }
        recipeRepository.deleteAll(authored);
        recipeRepository.flush();
        target = loadUser(id);
        userRepository.delete(target);

        if (!photoFiles.isEmpty()) {
            eventPublisher.publishEvent(new PhotoFilesDeleteEvent(photoFiles));
        }

        User actor = userRepository.findById(actorId).orElse(null);
        activityService.record(
                ActivityType.ADMIN_USER_DELETED,
                actor,
                null,
                "Deleted user " + targetName + " (" + recipeCount + " recipes removed)"
        );
        return Messages.userDeleted(targetName, recipeCount);
    }

    public static class UserGuardException extends RuntimeException {
        public UserGuardException(String message) {
            super(message);
        }
    }
}
