package com.app.shecare.dto;

import lombok.Data;

@Data
public class ChangePasswordRequest {
    private String currentPassword; // Optional if Google-login user setting a password for the first time
    private String newPassword;
}