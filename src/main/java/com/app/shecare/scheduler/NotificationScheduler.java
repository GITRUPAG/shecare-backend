package com.app.shecare.scheduler;

import com.app.shecare.entity.User;
import com.app.shecare.repository.UserRepository;
import com.app.shecare.service.NotificationService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationScheduler {

    private final UserRepository userRepository;
    private final NotificationService notificationService;

    // ─── Weekly Voice SOS & Emergency Contact Check (Sundays at 6:00 PM IST) ──
    @Scheduled(cron = "0 0 18 * * SUN", zone = "Asia/Kolkata")
    public void sendWeeklySafetyCheck() {
        log.info("🛡️ Starting weekly Voice SOS safety check job...");

        List<User> users = userRepository.findAll();
        for (User user : users) {
            try {
                notificationService.sendToUser(
                        user.getId(),
                        "Sunday safety reset 🛡️",
                        "Takes 10 seconds: check your emergency contacts and make sure 'Danger Danger' Voice Guard is turned on for the week.",
                        "SAFETY_CHECK",
                        "Home"
                );
            } catch (Exception e) {
                log.error("❌ Safety check notification failed for user {}: {}", user.getId(), e.getMessage());
            }
        }

        log.info("✅ Weekly Voice SOS safety check completed");
    }

    // ─── Mid-week Community Highlight (Wednesdays at 7:00 PM IST) ─────────────
    @Scheduled(cron = "0 0 19 * * WED", zone = "Asia/Kolkata")
    public void sendWeeklyCommunityHighlight() {
        log.info("🔥 Starting mid-week community highlight job...");

        List<User> users = userRepository.findAll();
        for (User user : users) {
            try {
                notificationService.sendToUser(
                        user.getId(),
                        "Mid-week tea in SheCare Circle ☕",
                        "New polls, real talk, and anonymous confessions are live. Tap to see what everyone's talking about.",
                        "COMMUNITY_DIGEST",
                        "Community"
                );
            } catch (Exception e) {
                log.error("❌ Community highlight failed for user {}: {}", user.getId(), e.getMessage());
            }
        }

        log.info("✅ Mid-week community highlight completed");
    }
}