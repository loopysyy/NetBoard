package com.example.netboard.dto;

import com.example.netboard.domain.UserRole;
import com.example.netboard.domain.UserStatus;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;

/**
 * Admin account patch. Only ACTIVE/DISABLED are accepted for status and ADMIN/MEMBER for role;
 * presence flags distinguish "omitted" from "explicit null".
 */
public class AdminUpdateUserRequest {

    private UserStatus status;
    private UserRole role;

    private boolean statusPresent;
    private boolean rolePresent;

    @JsonSetter("status")
    public void setStatus(UserStatus status) {
        this.status = status;
        this.statusPresent = true;
    }

    @JsonSetter("role")
    public void setRole(UserRole role) {
        this.role = role;
        this.rolePresent = true;
    }

    @JsonIgnore
    public boolean isEmpty() {
        return !(statusPresent || rolePresent);
    }

    @JsonIgnore
    public boolean isStatusPresent() {
        return statusPresent;
    }

    @JsonIgnore
    public boolean isRolePresent() {
        return rolePresent;
    }

    public UserStatus getStatus() {
        return status;
    }

    public UserRole getRole() {
        return role;
    }
}