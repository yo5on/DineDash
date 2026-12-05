package com.dinedash.user;

import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UserService {

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;

    public UserService(AppUserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public AppUser create(String fullName, String email, String rawPassword, Role role, Long counterId) {
        if (role == Role.COUNTER_STAFF && counterId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Counter staff must be assigned to a counter");
        }
        if (role != Role.COUNTER_STAFF) {
            counterId = null;
        }
        String normalised = normalise(email);
        if (users.existsByEmail(normalised)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
        }
        return users.save(new AppUser(fullName.trim(), normalised, passwordEncoder.encode(rawPassword), role, counterId));
    }

    /** Returns the user only if the password matches; same failure for unknown email and wrong password. */
    @Transactional(readOnly = true)
    public AppUser authenticate(String email, String rawPassword) {
        return users.findByEmail(normalise(email))
                .filter(u -> passwordEncoder.matches(rawPassword, u.getPasswordHash()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));
    }

    @Transactional(readOnly = true)
    public AppUser get(long id) {
        return users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User no longer exists"));
    }

    static String normalise(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
