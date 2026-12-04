package com.example.netboard.service;

import com.example.netboard.domain.UserEntity;
import com.example.netboard.domain.UserRole;
import com.example.netboard.domain.UserStatus;
import com.example.netboard.dto.LoginRequest;
import com.example.netboard.dto.LoginResponse;
import com.example.netboard.dto.PasswordChangeRequest;
import com.example.netboard.dto.ProfileUpdateRequest;
import com.example.netboard.dto.RegisterRequest;
import com.example.netboard.dto.UserPublic;
import com.example.netboard.exception.ApiErrors;
import com.example.netboard.repository.UserRepository;
import com.example.netboard.security.AuthRateLimiter;
import com.example.netboard.security.SessionInfo;
import com.example.netboard.security.SessionService;
import com.example.netboard.validation.TextRules;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Account use cases: registration with join code, login/logout, self-service profile and password
 * changes. Authorization rules for the board live in {@link TaskService}/{@link AdminService}; this
 * service only decides who may authenticate.
 */
@Service
public class AuthService {

    private static final int ATTEMPTS_PER_MINUTE = 10;
    private static final int MAX_EMAIL_LENGTH = 120;
    private static final int MAX_PHONE_LENGTH = 32;
    private static final int MAX_DEPARTMENT_LENGTH = 40;
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_PASSWORD_LENGTH = 64;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final SessionService sessionService;
    private final AuthRateLimiter rateLimiter;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       SessionService sessionService, AuthRateLimiter rateLimiter) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.sessionService = sessionService;
        this.rateLimiter = rateLimiter;
    }

    @Transactional
    public UserPublic register(RegisterRequest request, String clientIp) {
        rateLimiter.check("register:" + clientIp, ATTEMPTS_PER_MINUTE,
                "注册尝试过于频繁，请稍后再试");

        String username = request.getUsername().strip();
        String nickname = request.getNickname().strip();
        String email = TextRules.normalizeOptional(request.getEmail());
        String phone = TextRules.normalizeOptional(request.getPhone());
        String department = TextRules.normalizeOptional(request.getDepartment());

        Map<String, String> errors = TextRules.newErrors();
        validateEmail(email, errors);
        TextRules.validateOptionalText("phone", phone, MAX_PHONE_LENGTH, errors);
        TextRules.validateOptionalText("department", department, MAX_DEPARTMENT_LENGTH, errors);
        if (!errors.isEmpty()) {
            throw ApiErrors.validation(errors);
        }

        // Validate the shared secret before touching the users table.
        if (!sessionService.joinCodeMatches(request.getJoinCode())) {
            throw ApiErrors.invalidJoinCode();
        }
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw ApiErrors.usernameTaken(username);
        }

        Instant now = Instant.now();
        UserEntity user = new UserEntity(UUID.randomUUID().toString(), username,
                passwordEncoder.encode(request.getPassword()), nickname, UserRole.MEMBER,
                UserStatus.PENDING, now, now);
        user.setEmail(email);
        user.setPhone(phone);
        user.setDepartment(department);
        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Lost a race on the case-insensitive unique index.
            throw ApiErrors.usernameTaken(username);
        }
        return UserMapper.toPublic(user);
    }

    @Transactional
    public LoginResponse login(LoginRequest request, String clientIp) {
        String username = request.getUsername().strip();
        rateLimiter.check("login:" + clientIp + ":" + username.toLowerCase(Locale.ROOT),
                ATTEMPTS_PER_MINUTE, "登录尝试过于频繁，请稍后再试");

        Optional<UserEntity> found = userRepository.findByUsernameIgnoreCase(username);
        if (found.isEmpty()
                || !passwordEncoder.matches(request.getPassword(), found.get().getPasswordHash())) {
            throw ApiErrors.invalidCredentials();
        }
        UserEntity user = found.get();
        switch (user.getStatus()) {
            case ACTIVE -> {
                // allowed
            }
            case PENDING -> throw ApiErrors.accountPending();
            case DISABLED, REJECTED -> throw ApiErrors.accountDisabled(user.getStatus().name());
        }

        Instant now = Instant.now();
        user.setLastLoginAt(now);
        userRepository.save(user);

        SessionInfo session = sessionService.create(user.getId(), user.getUsername(),
                user.getNickname(), user.getRole().name());
        return new LoginResponse(session.token(), sessionService.expiresInSeconds(),
                UserMapper.toPublic(user));
    }

    @Transactional(readOnly = true)
    public UserPublic me(SessionInfo session) {
        return UserMapper.toPublic(requireUser(session.userId()));
    }

    public void logout(String token) {
        sessionService.revoke(token);
    }

    @Transactional
    public UserPublic updateProfile(SessionInfo session, ProfileUpdateRequest request) {
        if (request == null || request.isEmpty()) {
            throw ApiErrors.validation(Map.of("changes", "至少需要提交一个要修改的字段"));
        }
        UserEntity user = requireUser(session.userId());
        Map<String, String> errors = TextRules.newErrors();

        if (request.isNicknamePresent()) {
            String nickname = TextRules.normalizeOptional(request.getNickname());
            if (nickname == null) {
                errors.put("nickname", "昵称不能为空");
            } else {
                int length = nickname.codePointCount(0, nickname.length());
                if (length < 2 || length > 16) {
                    errors.put("nickname", "昵称长度必须为 2 到 16 个字符");
                }
                user.setNickname(nickname);
            }
        }
        if (request.isEmailPresent()) {
            String email = TextRules.normalizeOptional(request.getEmail());
            validateEmail(email, errors);
            user.setEmail(email);
        }
        if (request.isPhonePresent()) {
            String phone = TextRules.normalizeOptional(request.getPhone());
            TextRules.validateOptionalText("phone", phone, MAX_PHONE_LENGTH, errors);
            user.setPhone(phone);
        }
        if (request.isDepartmentPresent()) {
            String department = TextRules.normalizeOptional(request.getDepartment());
            TextRules.validateOptionalText("department", department, MAX_DEPARTMENT_LENGTH, errors);
            user.setDepartment(department);
        }
        if (request.isBioPresent()) {
            String bio = TextRules.normalizeOptional(request.getBio());
            TextRules.validateOptionalText("bio", bio, 200, errors);
            user.setBio(bio);
        }
        if (!errors.isEmpty()) {
            throw ApiErrors.validation(errors);
        }

        user.setUpdatedAt(Instant.now());
        userRepository.save(user);
        sessionService.updateNicknameForUser(user.getId(), user.getNickname());
        return UserMapper.toPublic(user);
    }

    @Transactional
    public void changePassword(SessionInfo session, PasswordChangeRequest request, String token) {
        UserEntity user = requireUser(session.userId());
        String currentPassword = request == null ? null : request.getCurrentPassword();
        String newPassword = request == null ? null : request.getNewPassword();

        Map<String, String> errors = TextRules.newErrors();
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            errors.put("currentPassword", "当前密码不正确");
        }
        int newLength = newPassword == null ? 0 : newPassword.codePointCount(0, newPassword.length());
        if (newLength < MIN_PASSWORD_LENGTH || newLength > MAX_PASSWORD_LENGTH) {
            errors.put("newPassword", "新密码长度必须为 8 到 64 个字符");
        }
        if (!errors.isEmpty()) {
            throw ApiErrors.validation(errors);
        }

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setUpdatedAt(Instant.now());
        userRepository.save(user);
        // A password change invalidates every other session of this account.
        sessionService.revokeOtherSessions(user.getId(), token);
    }

    private UserEntity requireUser(String userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> ApiErrors.unauthorized("账号不存在或已被删除"));
    }

    private void validateEmail(String email, Map<String, String> errors) {
        if (email == null) {
            return;
        }
        int length = email.codePointCount(0, email.length());
        if (length > MAX_EMAIL_LENGTH) {
            errors.put("email", "邮箱长度不能超过 " + MAX_EMAIL_LENGTH + " 个字符");
        } else if (email.indexOf('@') < 0) {
            errors.put("email", "邮箱格式不正确");
        }
    }
}