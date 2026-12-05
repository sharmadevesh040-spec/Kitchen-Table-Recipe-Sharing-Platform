package com.kitchentable.config;

/**
 * Centralized user-facing flash, confirmation, and error messages.
 */
public final class Messages {

    private Messages() {
    }

    public static final String REGISTRATION_CLOSED = "Registration is currently closed.";
    public static final String REGISTRATION_SUCCESS = "Account created. You can now sign in.";
    public static final String LOGIN_INVALID = "Invalid email or password.";
    public static final String LOGIN_DISABLED = "This account is disabled.";
    public static final String LOGOUT_SUCCESS = "You have been signed out.";
    public static final String EMAIL_ALREADY_IN_USE = "An account with that email already exists.";
    public static final String PASSWORD_MISMATCH = "Password and confirmation must match.";

    public static final String SELF_DELETE_FORBIDDEN = "You cannot delete your own account.";
    public static final String LAST_ADMIN_GUARD = "You cannot delete, demote, or disable the last enabled admin.";

    public static final String SETTINGS_UPDATED = "Settings updated.";

    public static final String RECIPE_SHARED_PENDING = "Recipe shared. An admin will review it before it appears publicly.";
    public static final String RECIPE_SHARED_PUBLISHED = "Recipe shared and published.";
    public static final String RECIPE_UPDATED_PENDING = "Recipe updated. An admin will review it before it appears publicly.";
    public static final String RECIPE_UPDATED_REQUEUED = "Recipe updated and returned to pending review.";
    public static final String RECIPE_UPDATED_PUBLISHED = "Recipe updated and published.";

    public static final String INVALID_STATUS_TRANSITION = "Invalid recipe status transition.";
    public static final String REJECTION_REASON_REQUIRED = "Rejection reason must be at least 5 characters.";

    public static final String PHOTO_TOO_LARGE = "Each photo must be 5 MB or smaller.";
    public static final String PHOTO_INVALID_TYPE = "Only JPEG, PNG, and WebP photos are allowed.";

    public static final String RATING_SAVED = "Thanks, your rating is saved.";
    public static final String RATING_UPDATED = "Your rating was updated.";
    public static final String RATINGS_DISABLED = "Ratings are currently disabled.";
    public static final String CANNOT_RATE_OWN_RECIPE = "You cannot rate your own recipe.";

    public static final String COMMENT_POSTED = "Comment posted.";
    public static final String COMMENT_DELETED = "Comment deleted.";
    public static final String COMMENTS_DISABLED = "Comments are currently disabled.";
    public static final String FEEDBACK_ONLY_APPROVED = "Only approved recipes can receive ratings or comments.";

    public static String userCreated(String name) {
        return "User " + name + " created.";
    }

    public static String userUpdated(String name) {
        return "User " + name + " updated.";
    }

    public static String userDeleted(String name, int removedRecipes) {
        if (removedRecipes == 0) {
            return "User " + name + " deleted.";
        }
        if (removedRecipes == 1) {
            return "User " + name + " deleted. 1 recipe removed.";
        }
        return "User " + name + " deleted. " + removedRecipes + " recipes removed.";
    }

    public static String recipeApproved(String title) {
        return "Recipe \"" + title + "\" approved.";
    }

    public static String recipeRejected(String title) {
        return "Recipe \"" + title + "\" rejected.";
    }

    public static String recipeDeleted(String title) {
        return "Recipe \"" + title + "\" deleted.";
    }

    public static String tooManyPhotos(int maxPhotos) {
        return "You can attach up to " + maxPhotos + " photos per recipe.";
    }
}
