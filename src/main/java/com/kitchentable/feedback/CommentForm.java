package com.kitchentable.feedback;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CommentForm(
        @NotBlank(message = "Comment cannot be empty.")
        @Size(max = 1000, message = "Comment must be 1000 characters or fewer.")
        String body
) {
    public static CommentForm empty() {
        return new CommentForm("");
    }
}
