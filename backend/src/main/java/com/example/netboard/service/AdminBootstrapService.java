package com.example.netboard.service;

import com.example.netboard.config.AppProperties;
import com.example.netboard.domain.UserEntity;
import com.example.netboard.domain.UserRole;
import com.example.netboard.domain.UserStatus;
import com.example.netboard.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Seeds the initial administrator on first start (and recovers the board if no ACTIVE ADMIN is
 * left). Credentials always come from the environment; the password is never logged.
 */
@Service
public class AdminBootstrapService {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapService.class);
    private static final String BOOTSTRAP_ACTOR = "system";
    private static final String DEFAULT_ADMIN_NICKNAME = "管理员";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties properties;

    public AdminBootstrapService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                                 AppProperties properties) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @Transactional
    public void ensureBootstrapAdmin() {
        if (userRepository.existsByRoleAndStatus(UserRole.ADMIN, UserStatus.ACTIVE)) {
            return;
        }
        String username = properties.getAdminUsername() == null ? "" : properties.getAdminUsername().strip();
        String password = properties.getAdminPassword();
        if (!username.matches("^[A-Za-z][A-Za-z0-9_.-]{3,19}$")) {
            throw new IllegalStateException(
                    "NETBOARD_ADMIN_USERNAME must be 4-20 characters, start with a letter and contain only letters, digits, '_', '.' or '-'.");
        }
        if (password == null || password.length() < 8 || password.length() > 64) {
            throw new IllegalStateException(
                    "NETBOARD_ADMIN_PASSWORD must be 8-64 characters long.");
        }

        Instant now = Instant.now();
        Optional<UserEntity> existing = userRepository.findByUsernameIgnoreCase(username);
        if (existing.isPresent()) {
            // A non-admin account already owns the bootstrap username: promote and re-key it so the
            // operator can always recover the board with the configured credentials.
            UserEntity user = existing.get();
            user.setRole(UserRole.ADMIN);
            user.setStatus(UserStatus.ACTIVE);
            user.setPasswordHash(passwordEncoder.encode(password));
            user.setApprovedAt(now);
            user.setApprovedBy(BOOTSTRAP_ACTOR);
            user.setUpdatedAt(now);
            userRepository.save(user);
            log.info("Bootstrap admin: promoted existing account '{}' to ACTIVE ADMIN", username);
            return;
        }

        UserEntity admin = new UserEntity(UUID.randomUUID().toString(), username,
                passwordEncoder.encode(password), DEFAULT_ADMIN_NICKNAME, UserRole.ADMIN,
                UserStatus.ACTIVE, now, now);
        admin.setApprovedAt(now);
        admin.setApprovedBy(BOOTSTRAP_ACTOR);
        userRepository.save(admin);
        log.info("Bootstrap admin: created ACTIVE ADMIN account '{}'", username);
    }
}