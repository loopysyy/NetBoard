package com.example.netboard.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;

/**
 * Profile patch. Presence flags let the client clear optional fields by sending {@code null}.
 */
public class ProfileUpdateRequest {

    private String nickname;
    private String email;
    private String phone;
    private String department;
    private String bio;

    private boolean nicknamePresent;
    private boolean emailPresent;
    private boolean phonePresent;
    private boolean departmentPresent;
    private boolean bioPresent;

    @JsonSetter("nickname")
    public void setNickname(String nickname) {
        this.nickname = nickname;
        this.nicknamePresent = true;
    }

    @JsonSetter("email")
    public void setEmail(String email) {
        this.email = email;
        this.emailPresent = true;
    }

    @JsonSetter("phone")
    public void setPhone(String phone) {
        this.phone = phone;
        this.phonePresent = true;
    }

    @JsonSetter("department")
    public void setDepartment(String department) {
        this.department = department;
        this.departmentPresent = true;
    }

    @JsonSetter("bio")
    public void setBio(String bio) {
        this.bio = bio;
        this.bioPresent = true;
    }

    @JsonIgnore
    public boolean isEmpty() {
        return !(nicknamePresent || emailPresent || phonePresent || departmentPresent || bioPresent);
    }

    @JsonIgnore
    public boolean isNicknamePresent() {
        return nicknamePresent;
    }

    @JsonIgnore
    public boolean isEmailPresent() {
        return emailPresent;
    }

    @JsonIgnore
    public boolean isPhonePresent() {
        return phonePresent;
    }

    @JsonIgnore
    public boolean isDepartmentPresent() {
        return departmentPresent;
    }

    @JsonIgnore
    public boolean isBioPresent() {
        return bioPresent;
    }

    // The service validates code-point lengths explicitly (nickname 2–16, email ≤120 + '@',
    // phone ≤32, department ≤40, bio ≤200), so no bean-validation annotations are needed here.
    public String getBio() {
        return bio;
    }

    public String getNickname() {
        return nickname;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getDepartment() {
        return department;
    }
}