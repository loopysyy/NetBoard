package com.example.netboard.web;

import com.example.netboard.dto.LoginRequest;
import com.example.netboard.dto.LoginResponse;
import com.example.netboard.dto.RegisterRequest;
import com.example.netboard.dto.RegisterResponse;
import com.example.netboard.dto.UserPublic;
import com.example.netboard.security.AuthInterceptor;
import com.example.netboard.security.SessionInfo;
import com.example.netboard.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<RegisterResponse> register(@Valid @RequestBody RegisterRequest request,
                                                     HttpServletRequest httpRequest) {
        UserPublic user = authService.register(request, clientKey(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED).body(new RegisterResponse(user));
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        return authService.login(request, clientKey(httpRequest));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestAttribute(AuthInterceptor.TOKEN_ATTRIBUTE) String token) {
        authService.logout(token);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    @GetMapping("/me")
    public UserPublic me(@RequestAttribute(AuthInterceptor.SESSION_ATTRIBUTE) SessionInfo session) {
        return authService.me(session);
    }

    private String clientKey(HttpServletRequest request) {
        // X-Forwarded-For is spoofable; this is a single-instance LAN app, so the socket address
        // is the only trustworthy limiter key.
        return request.getRemoteAddr();
    }
}