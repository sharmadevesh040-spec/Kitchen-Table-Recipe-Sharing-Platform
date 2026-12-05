package com.kitchentable.recipe;

public enum RecipeCategory {
    BREAKFAST("Breakfast"),
    MAIN_COURSE("Main course"),
    SNACK("Snack"),
    SIDE_DISH("Side dish"),
    DESSERT("Dessert"),
    BEVERAGE("Beverage");

    private final String label;

    RecipeCategory(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
