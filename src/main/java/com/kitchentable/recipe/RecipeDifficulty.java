package com.kitchentable.recipe;

public enum RecipeDifficulty {
    EASY("Easy"),
    MEDIUM("Medium"),
    HARD("Hard");

    private final String label;

    RecipeDifficulty(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
