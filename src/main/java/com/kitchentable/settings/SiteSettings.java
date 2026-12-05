package com.kitchentable.settings;

public record SiteSettings(
        String siteName,
        boolean registrationOpen,
        boolean recipesAutoApprove,
        boolean ratingsEnabled,
        boolean commentsEnabled,
        int recipesPageSize,
        int recipesMaxPhotos
) {
    public static final String KEY_SITE_NAME = "site.name";
    public static final String KEY_REGISTRATION_OPEN = "registration.open";
    public static final String KEY_RECIPES_AUTO_APPROVE = "recipes.autoApprove";
    public static final String KEY_RATINGS_ENABLED = "ratings.enabled";
    public static final String KEY_COMMENTS_ENABLED = "comments.enabled";
    public static final String KEY_RECIPES_PAGE_SIZE = "recipes.pageSize";
    public static final String KEY_RECIPES_MAX_PHOTOS = "recipes.maxPhotos";

    public static SiteSettings defaults() {
        return new SiteSettings("Kitchen Table", true, false, true, true, 12, 5);
    }

    public SettingsForm toForm() {
        return new SettingsForm(
                siteName,
                registrationOpen,
                recipesAutoApprove,
                ratingsEnabled,
                commentsEnabled,
                recipesPageSize,
                recipesMaxPhotos
        );
    }
}
