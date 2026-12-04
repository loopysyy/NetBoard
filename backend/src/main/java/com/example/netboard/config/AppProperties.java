package com.example.netboard.config;

import jakarta.annotation.PostConstruct;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * Application configuration. Credentials are never hard-coded here: the join code, the bootstrap
 * administrator password and the database password come from environment variables (see
 * .env.example / README).
 */
@ConfigurationProperties(prefix = "netboard")
public class AppProperties {

    private String joinCode;
    private List<String> allowedOrigins = new ArrayList<>();
    private long sessionTtlSeconds = 7200;
    private int maxSessions = 20;
    private int maxTasks = 200;
    private int maxWsConnections = 20;
    private int wsAuthTimeoutSeconds = 5;

    /** Bootstrap administrator account created on first start when no ACTIVE ADMIN exists. */
    private String adminUsername;
    private String adminPassword;

    @PostConstruct
    void validate() {
        if (joinCode == null || joinCode.isBlank()) {
            throw new IllegalStateException(
                    "NETBOARD_JOIN_CODE is required. Copy .env.example to .env, set a demo join code, and start with the provided script.");
        }
        if (adminUsername == null || adminUsername.isBlank()) {
            throw new IllegalStateException(
                    "NETBOARD_ADMIN_USERNAME is required: it seeds the initial administrator account when the board has no ACTIVE ADMIN yet.");
        }
        if (adminPassword == null || adminPassword.isBlank()) {
            throw new IllegalStateException(
                    "NETBOARD_ADMIN_PASSWORD is required: it seeds the initial administrator account when the board has no ACTIVE ADMIN yet.");
        }
        if (allowedOrigins == null || allowedOrigins.isEmpty()) {
            allowedOrigins = new ArrayList<>(List.of("http://localhost:5173", "http://127.0.0.1:5173"));
        }
        if (sessionTtlSeconds <= 0) {
            sessionTtlSeconds = 7200;
        }
        if (maxSessions <= 0) {
            maxSessions = 20;
        }
        if (maxTasks <= 0) {
            maxTasks = 200;
        }
        if (maxWsConnections <= 0) {
            maxWsConnections = 20;
        }
        if (wsAuthTimeoutSeconds <= 0) {
            wsAuthTimeoutSeconds = 5;
        }
    }

    public String getJoinCode() {
        return joinCode;
    }

    public void setJoinCode(String joinCode) {
        this.joinCode = joinCode;
    }

    public List<String> getAllowedOrigins() {
        return allowedOrigins;
    }

    public void setAllowedOrigins(List<String> allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }

    public long getSessionTtlSeconds() {
        return sessionTtlSeconds;
    }

    public void setSessionTtlSeconds(long sessionTtlSeconds) {
        this.sessionTtlSeconds = sessionTtlSeconds;
    }

    public int getMaxSessions() {
        return maxSessions;
    }

    public void setMaxSessions(int maxSessions) {
        this.maxSessions = maxSessions;
    }

    public int getMaxTasks() {
        return maxTasks;
    }

    public void setMaxTasks(int maxTasks) {
        this.maxTasks = maxTasks;
    }

    public int getMaxWsConnections() {
        return maxWsConnections;
    }

    public void setMaxWsConnections(int maxWsConnections) {
        this.maxWsConnections = maxWsConnections;
    }

    public int getWsAuthTimeoutSeconds() {
        return wsAuthTimeoutSeconds;
    }

    public void setWsAuthTimeoutSeconds(int wsAuthTimeoutSeconds) {
        this.wsAuthTimeoutSeconds = wsAuthTimeoutSeconds;
    }

    public String getAdminUsername() {
        return adminUsername;
    }

    public void setAdminUsername(String adminUsername) {
        this.adminUsername = adminUsername;
    }

    public String getAdminPassword() {
        return adminPassword;
    }

    public void setAdminPassword(String adminPassword) {
        this.adminPassword = adminPassword;
    }
}