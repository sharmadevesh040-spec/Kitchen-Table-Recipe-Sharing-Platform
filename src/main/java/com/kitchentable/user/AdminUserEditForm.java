package com.kitchentable.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AdminUserEditForm(
        @NotBlank(message = "Name is required.")
        @Size(min = 2, max = 80, message = "Name must be between 2 and 80 characters.")
        String name,

        @NotBlank(message = "Email is required.")
        @Email(message = "Enter a valid email address.")
        @Size(max = 160, message = "Email must be 160 characters or fewer.")
        String email,

        @NotNull(message = "Role is required.")
        Role role,

        String password,

        Boolean enabled
) {
    public boolean isEnabledFlag() {
        return Boolean.TRUE.equals(enabled);
    }

    public static AdminUserEditForm fromUser(User user) {
        return new AdminUserEditForm(
                user.getName(),
                user.getEmail(),
                user.getRole(),
                "",
                user.isEnabled()
        );
    }
}
