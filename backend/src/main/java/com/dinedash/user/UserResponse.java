package com.dinedash.user;

public record UserResponse(Long id, String fullName, String email, Role role, Long counterId) {

    public static UserResponse of(AppUser user) {
        return new UserResponse(user.getId(), user.getFullName(), user.getEmail(), user.getRole(), user.getCounterId());
    }
}
