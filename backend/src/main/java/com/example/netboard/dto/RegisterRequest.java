package com.example.netboard.dto;

import com.example.netboard.validation.UnicodeLength;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class RegisterRequest {

    @NotBlank(message = "用户名不能为空")
    @Pattern(regexp = "^[A-Za-z][A-Za-z0-9_.-]{3,19}$",
            message = "用户名需以字母开头，长度 4 到 20，仅含字母、数字、下划线、点和短横线")
    private String username;

    @NotBlank(message = "密码不能为空")
    @Size(min = 8, max = 64, message = "密码长度必须为 8 到 64 个字符")
    private String password;

    @NotBlank(message = "昵称不能为空")
    @UnicodeLength(min = 2, max = 16, trim = true, message = "昵称长度必须为 2 到 16 个字符")
    private String nickname;

    @NotBlank(message = "加入码不能为空")
    @Size(max = 128, message = "加入码不合法")
    private String joinCode;

    @UnicodeLength(min = 0, max = 120, trim = true, message = "邮箱长度不能超过 120 个字符")
    private String email;

    @UnicodeLength(min = 0, max = 32, trim = true, message = "手机号长度不能超过 32 个字符")
    private String phone;

    @UnicodeLength(min = 0, max = 40, trim = true, message = "部门长度不能超过 40 个字符")
    private String department;

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public String getJoinCode() {
        return joinCode;
    }

    public void setJoinCode(String joinCode) {
        this.joinCode = joinCode;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
    }
}