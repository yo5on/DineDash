package com.dinedash.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Creates the first admin from ADMIN_EMAIL / ADMIN_PASSWORD so staff accounts can be made. Does nothing if unset. */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserService userService;
    private final AppUserRepository users;
    private final String email;
    private final String password;

    public AdminBootstrap(UserService userService, AppUserRepository users,
                          @Value("${dinedash.admin.email:}") String email,
                          @Value("${dinedash.admin.password:}") String password) {
        this.userService = userService;
        this.users = users;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isBlank() || password.isBlank() || users.existsByEmail(UserService.normalise(email))) {
            return;
        }
        if (password.length() < 8) {
            throw new IllegalStateException("ADMIN_PASSWORD must be at least 8 characters");
        }
        userService.create("Administrator", email, password, Role.ADMIN, null);
        log.info("Created initial admin account {}", email);
    }
}
