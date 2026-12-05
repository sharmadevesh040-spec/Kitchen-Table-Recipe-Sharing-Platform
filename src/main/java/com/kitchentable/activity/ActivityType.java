package com.kitchentable.activity;

public enum ActivityType {
    USER_REGISTERED("User registered"),
    USER_LOGGED_IN("User signed in"),
    ADMIN_USER_CREATED("User created by admin"),
    ADMIN_USER_UPDATED("User updated by admin"),
    ADMIN_USER_DELETED("User deleted by admin"),
    RECIPE_SUBMITTED("Recipe shared"),
    RECIPE_EDITED("Recipe edited"),
    RECIPE_APPROVED("Recipe approved"),
    RECIPE_REJECTED("Recipe rejected"),
    RECIPE_DELETED("Recipe deleted"),
    RATING_ADDED("Rating added"),
    RATING_UPDATED("Rating updated"),
    COMMENT_ADDED("Comment posted"),
    COMMENT_DELETED("Comment deleted"),
    SETTINGS_UPDATED("Settings updated");

    private final String label;

    ActivityType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
