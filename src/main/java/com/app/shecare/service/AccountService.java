package com.app.shecare.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.app.shecare.entity.User;
import com.app.shecare.repository.DeviceFcmTokenRepository;
import com.app.shecare.repository.ProfileRepository;
import com.app.shecare.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class AccountService {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Kolkata");
    private static final int GRACE_PERIOD_DAYS = 7;

    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;
    private final DeviceFcmTokenRepository tokenRepository;

    // ─── DEACTIVATE (temporary pause) ─────────────────────────────────────────
    @Transactional
    public void deactivateAccount(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        user.setDeactivated(true);
        user.setEnabled(false);
        userRepository.save(user);

        // Stop push notifications while deactivated
        tokenRepository.deleteByUserId(userId);
        log.info("Account deactivated for user {}", userId);
    }

    // ─── ACTIVATE (re-enable deactivated account) ─────────────────────────────
    @Transactional
    public void activateAccount(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        if (user.getDeletedAt() != null) {
            // If within grace period, clear deletion mark too
            LocalDateTime cutoff = LocalDateTime.now(APP_ZONE).minusDays(GRACE_PERIOD_DAYS);
            if (user.getDeletedAt().isBefore(cutoff)) {
                throw new IllegalStateException("Account deletion grace period has expired");
            }
            user.setDeletedAt(null);
        }

        user.setDeactivated(false);
        user.setEnabled(true);
        userRepository.save(user);
        log.info("Account activated for user {}", userId);
    }

    // ─── SOFT DELETE (starts 7-day grace period) ──────────────────────────────
    @Transactional
    public LocalDateTime requestAccountDeletion(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        LocalDateTime now = LocalDateTime.now(APP_ZONE);
        user.setDeletedAt(now);
        user.setDeactivated(false);
        user.setEnabled(false);
        userRepository.save(user);

        // Remove FCM tokens so no notifications go out during grace period
        tokenRepository.deleteByUserId(userId);

        LocalDateTime permanentDeleteDate = now.plusDays(GRACE_PERIOD_DAYS);
        log.info("Account {} scheduled for permanent deletion on {}", userId, permanentDeleteDate);
        return permanentDeleteDate;
    }

    // ─── CALL THIS IN YOUR LOGIN FLOW ─────────────────────────────────────────
    // Restores the account if the user logs back in within 7 days of deletion
    // or if the account was simply deactivated.
    @Transactional
    public String handleLoginRecovery(User user) {
        if (user.getDeletedAt() != null) {
            LocalDateTime cutoff = LocalDateTime.now(APP_ZONE).minusDays(GRACE_PERIOD_DAYS);
            if (user.getDeletedAt().isBefore(cutoff)) {
                throw new IllegalStateException("Account has been permanently deleted");
            }
            user.setDeletedAt(null);
            user.setDeactivated(false);
            user.setEnabled(true);
            userRepository.save(user);
            log.info("Restored user {} from pending deletion on login", user.getId());
            return "RESTORED";
        }

        if (user.isDeactivated()) {
            user.setDeactivated(false);
            user.setEnabled(true);
            userRepository.save(user);
            log.info("Reactivated user {} on login", user.getId());
            return "REACTIVATED";
        }

        return "ACTIVE";
    }

    // ─── PERMANENT PURGE (called by scheduler) ────────────────────────────────
    @Transactional
    public int purgeExpiredDeletedAccounts() {
        LocalDateTime cutoff = LocalDateTime.now(APP_ZONE).minusDays(GRACE_PERIOD_DAYS);
        List<User> expiredUsers = userRepository.findAllByDeletedAtIsNotNullAndDeletedAtBefore(cutoff);

        for (User user : expiredUsers) {
            Long userId = user.getId();
            // Delete child records first to avoid FK constraint errors
            tokenRepository.deleteByUserId(userId);
            profileRepository.deleteByUserId(userId);
            userRepository.delete(user);
            log.info("Permanently deleted user {} and associated data", userId);
        }

        return expiredUsers.size();
    }
}