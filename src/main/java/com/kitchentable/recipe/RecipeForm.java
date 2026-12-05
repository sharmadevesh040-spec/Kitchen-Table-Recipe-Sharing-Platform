package com.kitchentable.recipe;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RecipeForm(
        @NotBlank(message = "Title is required.")
        @Size(min = 3, max = 120, message = "Title must be between 3 and 120 characters.")
        String title,

        @NotBlank(message = "Summary is required.")
        @Size(min = 10, max = 300, message = "Summary must be between 10 and 300 characters.")
        String summary,

        @NotNull(message = "Category is required.")
        RecipeCategory category,

        @NotNull(message = "Difficulty is required.")
        RecipeDifficulty difficulty,

        @NotNull(message = "Prep minutes is required.")
        @Min(value = 0, message = "Prep minutes cannot be negative.")
        @Max(value = 1440, message = "Prep minutes must be 1440 or less.")
        Integer prepMinutes,

        @NotNull(message = "Cook minutes is required.")
        @Min(value = 0, message = "Cook minutes cannot be negative.")
        @Max(value = 1440, message = "Cook minutes must be 1440 or less.")
        Integer cookMinutes,

        @NotNull(message = "Servings is required.")
        @Min(value = 1, message = "Servings must be at least 1.")
        @Max(value = 100, message = "Servings must be 100 or less.")
        Integer servings,

        @NotBlank(message = "Ingredients are required.")
        String ingredients,

        @NotBlank(message = "Instructions are required.")
        String instructions
) {
    public static RecipeForm empty() {
        return new RecipeForm("", "", RecipeCategory.MAIN_COURSE, RecipeDifficulty.EASY, 15, 20, 4, "", "");
    }

    public static RecipeForm fromRecipe(Recipe recipe) {
        return new RecipeForm(
                recipe.getTitle(),
                recipe.getSummary(),
                recipe.getCategory(),
                recipe.getDifficulty(),
                recipe.getPrepMinutes(),
                recipe.getCookMinutes(),
                recipe.getServings(),
                recipe.getIngredientsText(),
                recipe.getInstructionsText()
        );
    }
}
