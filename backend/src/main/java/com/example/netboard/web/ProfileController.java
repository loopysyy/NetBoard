package com.example.netboard.web;

import com.example.netboard.dto.PasswordChangeRequest;
import com.example.netboard.dto.ProfileUpdateRequest;
import com.example.netboard.dto.UserPublic;
import com.example.netboard.security.AuthInterceptor;
import com.example.netboard.security.SessionInfo;
import com.example.netboard.service.AuthService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    private final AuthService authService;

    public ProfileController(AuthService authService) {
        this.authService = authService;
    }

    @PatchMapping
    public UserPublic update(@RequestAttribute(AuthInterceptor.SESSION_ATTRIBUTE) SessionInfo session,
                             @RequestBody ProfileUpdateRequest request) {
        return authService.updateProfile(session, request);
    }

    @PostMapping("/password")
    public ResponseEntity<Void> changePassword(
            @RequestAttribute(AuthInterceptor.SESSION_ATTRIBUTE) SessionInfo session,
            @RequestAttribute(AuthInterceptor.TOKEN_ATTRIBUTE) String token,
            @RequestBody PasswordChangeRequest request) {
        authService.changePassword(session, request, token);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }
}