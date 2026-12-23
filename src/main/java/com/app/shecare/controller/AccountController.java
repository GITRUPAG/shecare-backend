package com.app.shecare.controller;

import java.time.LocalDateTime;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.app.shecare.security.CustomUserDetails;
import com.app.shecare.service.AccountService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/account")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;

    @PostMapping("/deactivate")
    public ResponseEntity<?> deactivate(
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        accountService.deactivateAccount(userDetails.getId());
        return ResponseEntity.ok(Map.of(
                "status", "DEACTIVATED",
                "message", "Your account has been deactivated. Log in anytime to reactivate it."
        ));
    }

    @PostMapping("/activate")
    public ResponseEntity<?> activate(
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        accountService.activateAccount(userDetails.getId());
        return ResponseEntity.ok(Map.of(
                "status", "ACTIVE",
                "message", "Your account has been reactivated."
        ));
    }

    @DeleteMapping("/delete")
    public ResponseEntity<?> deleteAccount(
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        LocalDateTime permanentDeleteAt = accountService.requestAccountDeletion(userDetails.getId());
        return ResponseEntity.ok(Map.of(
                "status", "PENDING_DELETION",
                "permanentDeleteAt", permanentDeleteAt.toString(),
                "message", "Your account is scheduled for permanent deletion in 7 days. Log back in before then to restore it."
        ));
    }
}