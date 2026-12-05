package com.kitchentable.settings;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SettingsForm(
        @NotBlank(message = "Site name is required.")
        @Size(min = 2, max = 40, message = "Site name must be between 2 and 40 characters.")
        String siteName,

        boolean registrationOpen,
        boolean recipesAutoApprove,
        boolean ratingsEnabled,
        boolean commentsEnabled,

        @NotNull(message = "Page size is required.")
        @Min(value = 6, message = "Page size must be between 6 and 48.")
        @Max(value = 48, message = "Page size must be between 6 and 48.")
        Integer recipesPageSize,

        @NotNull(message = "Max photos is required.")
        @Min(value = 1, message = "Max photos must be between 1 and 8.")
        @Max(value = 8, message = "Max photos must be between 1 and 8.")
        Integer recipesMaxPhotos
) {
}
