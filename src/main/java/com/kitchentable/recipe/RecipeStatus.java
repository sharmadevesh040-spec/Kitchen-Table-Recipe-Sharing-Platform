package com.kitchentable.recipe;

public enum RecipeStatus {
    PENDING("Pending"),
    APPROVED("Approved"),
    REJECTED("Rejected");

    private final String label;

    RecipeStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
