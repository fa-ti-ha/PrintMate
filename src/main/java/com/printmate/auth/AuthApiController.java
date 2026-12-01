package com.printmate.auth;

import com.printmate.common.dto.AuthDtos.RegisterRequest;
import com.printmate.common.dto.AuthDtos.UserResponse;
import com.printmate.common.response.ApiResponse;
import com.printmate.user.User;
import com.printmate.user.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@Tag(name = "Authentication & User Info", description = "Endpoints for registration and current user profile")
public class AuthApiController {

    private final UserService userService;

    public AuthApiController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/auth/register")
    @Operation(summary = "Register a new customer account")
    public ResponseEntity<ApiResponse<UserResponse>> register(@Valid @RequestBody RegisterRequest request) {
        User user = userService.registerCustomer(
                request.fullName(),
                request.email(),
                request.password(),
                request.phone()
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Registration successful. Please log in.", UserResponse.fromEntity(user)));
    }

    @GetMapping("/users/me")
    @Operation(summary = "Get current authenticated user profile")
    public ResponseEntity<ApiResponse<UserResponse>> getCurrentUser(@AuthenticationPrincipal CustomUserDetails userDetails) {
        if (userDetails == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.error("Not authenticated"));
        }
        User user = userDetails.getUser();
        return ResponseEntity.ok(ApiResponse.ok(UserResponse.fromEntity(user)));
    }
}