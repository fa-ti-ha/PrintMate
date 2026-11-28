package com.printmate.common.dto;

import com.printmate.user.Role;
import com.printmate.user.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class AuthDtos {

    public record RegisterRequest(
            @NotBlank(message = "Full name is required")
            @Size(min = 2, max = 100, message = "Full name must be between 2 and 100 characters")
            String fullName,

            @NotBlank(message = "Email is required")
            @Email(message = "Invalid email format")
            @Size(max = 120)
            String email,

            @NotBlank(message = "Password is required")
            @Size(min = 6, max = 72, message = "Password must be between 6 and 72 characters")
            String password,

            @Size(max = 30) String phone
    ) {}

    public record ProfileUpdateRequest(@NotBlank @Size(min = 2, max = 100) String fullName, @Size(max = 30) String phone) {}

    public record UserResponse(
            Long id,
            String fullName,
            String email,
            String phone,
            Role role,
            boolean enabled
    ) {
        public static UserResponse fromEntity(User user) {
            return new UserResponse(
                    user.getId(),
                    user.getFullName(),
                    user.getEmail(),
                    user.getPhone(),
                    user.getRole(),
                    user.isEnabled()
            );
        }
    }
}
