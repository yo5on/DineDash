package com.dinedash.auth;

import com.dinedash.user.Role;
import com.dinedash.user.UserResponse;
import com.dinedash.user.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    public record RegisterRequest(
            @NotBlank(message = "Enter your full name") @Size(max = 120, message = "Name must be at most 120 characters") String fullName,
            @NotBlank(message = "Enter your email") @Email(message = "Enter a valid email address")
            @Size(max = 160, message = "Email must be at most 160 characters") String email,
            @NotBlank(message = "Enter a password") @Size(min = 8, max = 72, message = "Password must be 8 to 72 characters") String password) {
    }

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {
    }

    public record TokenResponse(String accessToken, String tokenType, long expiresIn, UserResponse user) {
    }

    private final UserService userService;
    private final TokenService tokenService;

    public AuthController(UserService userService, TokenService tokenService) {
        this.userService = userService;
        this.tokenService = tokenService;
    }

    /** Self-registration is for students only; staff accounts are created by an admin. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return UserResponse.of(userService.create(request.fullName(), request.email(), request.password(), Role.STUDENT, null));
    }

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        var user = userService.authenticate(request.email(), request.password());
        return new TokenResponse(tokenService.issue(user), "Bearer", tokenService.ttlSeconds(), UserResponse.of(user));
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return UserResponse.of(userService.get(Long.parseLong(jwt.getSubject())));
    }
}
