package com.app.shecare.scheduler;

import com.app.shecare.entity.User;
import com.app.shecare.repository.UserRepository;
import com.app.shecare.service.NotificationService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Random;

/**
 * DailyEngagementScheduler — SheCare Gen-Z community, wellness & Voice SOS nudges.
 * All cron expressions explicitly use Asia/Kolkata (IST).
 * Quiet hours in NotificationService: 10:00 PM – 8:00 AM IST.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DailyEngagementScheduler {

    private final UserRepository userRepository;
    private final NotificationService notificationService;

    private final Random random = new Random();

    // ─── Morning Vibe Check — 8:05 AM IST ─────────────────────────────────────
    @Scheduled(cron = "0 5 8 * * ?", zone = "Asia/Kolkata")
    public void sendMorningVibe() {
        log.info("☀️ Morning vibe job started");
        dispatchToAll(() -> new NotifCopy(
            pick(MORNING_TITLES),
            pick(MORNING_BODIES)
        ), "DailyGreeting", "Home");
    }

    // ─── Water / Bestie Check #1 — 11:00 AM IST ───────────────────────────────
    @Scheduled(cron = "0 0 11 * * ?", zone = "Asia/Kolkata")
    public void sendWaterReminder1() {
        log.info("💧 Hydration check #1 started");
        dispatchToAll(() -> new NotifCopy(
            pick(WATER_TITLES),
            pick(WATER_BODIES)
        ), "WaterReminder", "Home");
    }

    // ─── Community Midday Buzz — 1:30 PM IST ──────────────────────────────────
    @Scheduled(cron = "0 30 13 * * ?", zone = "Asia/Kolkata")
    public void sendCommunityMidday() {
        log.info("💬 Community midday nudge started");
        dispatchToAll(() -> new NotifCopy(
            pick(COMMUNITY_TITLES),
            pick(COMMUNITY_BODIES)
        ), "COMMUNITY_DIGEST", "Community");
    }

    // ─── Afternoon Hydration — 4:00 PM IST ────────────────────────────────────
    @Scheduled(cron = "0 0 16 * * ?", zone = "Asia/Kolkata")
    public void sendWaterReminder2() {
        log.info("💧 Hydration check #2 started");
        dispatchToAll(() -> new NotifCopy(
            "4 PM reality check 👀",
            "Put down the iced coffee for 5 seconds and chug a glass of water. Your skin will thank us."
        ), "WaterReminder", "Home");
    }

    // ─── Evening Voice SOS Safety Check — 6:30 PM IST ─────────────────────────
    @Scheduled(cron = "0 30 18 * * ?", zone = "Asia/Kolkata")
    public void sendVoiceSosReminder() {
        log.info("🛡️ Evening Voice SOS reminder started");
        dispatchToAll(() -> new NotifCopy(
            pick(SOS_TITLES),
            pick(SOS_BODIES)
        ), "SAFETY_TIP", "Home");
    }

    // ─── Night Wind-Down & Community Poll — 9:00 PM IST ───────────────────────
    @Scheduled(cron = "0 0 21 * * ?", zone = "Asia/Kolkata")
    public void sendNightWindDown() {
        log.info("🌙 Night wind-down job started");
        dispatchToAll(() -> new NotifCopy(
            pick(NIGHT_TITLES),
            pick(NIGHT_BODIES)
        ), "COMMUNITY_DIGEST", "Community");
    }

    // ─── Core Dispatcher ──────────────────────────────────────────────────────
    private void dispatchToAll(CopySupplier supplier, String type, String screen) {
        List<User> users = userRepository.findAll();
        for (User user : users) {
            try {
                NotifCopy copy = supplier.get();
                notificationService.sendToUser(
                    user.getId(),
                    copy.title(),
                    copy.body(),
                    type,
                    screen
                );
            } catch (Exception e) {
                log.error("❌ Engagement notif failed for user {}: {}", user.getId(), e.getMessage());
            }
        }
    }

    // ─── Gen-Z Copy Pools ─────────────────────────────────────────────────────
    private static final String[] MORNING_TITLES = {
        "Main character energy only ✨",
        "Morning bestie, quick check-in 🌸",
        "Rise, hydrate, slay the day 💪",
        "No gatekeeping good vibes today 💜"
    };

    private static final String[] MORNING_BODIES = {
        "Drink water first, doomscroll later. Also make sure Voice Guard is on if you're heading out!",
        "You woke up and that's already a W. Take a deep breath and go own today.",
        "New day, zero drama. Drop your daily vibe check on SheCare Circle when you get a sec."
    };

    private static final String[] WATER_TITLES = {
        "Hydration check, don't lie 💧",
        "Drink water or your head hurts later 🚰",
        "Sip check bestie 🫧"
    };

    private static final String[] WATER_BODIES = {
        "Friendly reminder that iced coffee doesn't count as water. Grab a glass rn.",
        "Glowing skin + zero brain fog = just drink some water. You've got this!",
        "Pause whatever you're doing and take 5 sips. Your future self says thanks."
    };

    private static final String[] COMMUNITY_TITLES = {
        "The Circle is spilling tea ☕",
        "New anonymous confession in Circle 👀",
        "Quick poll just dropped — vote! 📊",
        "Your take is needed in the Circle 💬"
    };

    private static final String[] COMMUNITY_BODIES = {
        "Girls are sharing real stories, hot takes, and advice right now. Come hang out!",
        "Someone just asked a question you probably have an opinion on. Go drop a reply.",
        "Anonymous mode is ON — vent, ask anything, or hype someone up in SheCare Circle."
    };

    private static final String[] SOS_TITLES = {
        "Heading out? Flip on Voice Guard 🛡️",
        "Quick safety flex before you leave 🚨",
        "One phrase. Instant backup. 🎙️",
        "Just checking — is your SOS ready? 💜"
    };

    private static final String[] SOS_BODIES = {
        "Say 'Danger Danger' hands-free if you ever feel unsafe — instant live location goes straight to your contacts.",
        "Late commute or solo walk? Keep Voice Guard armed and make sure your trusted contacts are updated.",
        "Your phone can't always be unlocked fast. Voice SOS works in the background when you need it most."
    };

    private static final String[] NIGHT_TITLES = {
        "Nightly vibe check before bed 🌙",
        "Log off, protect your peace 💜",
        "Unwind in the Circle? ✨",
        "Bedtime check-in, queen 👑"
    };

    private static final String[] NIGHT_BODIES = {
        "Drop how your day actually went anonymously in SheCare Circle, then get some real sleep.",
        "You handled a lot today. Drink some water, charge your phone, and rest up.",
        "Quick reminder: tomorrow's you deserves 7+ hours of sleep. Night from SheCare!"
    };

    private String pick(String[] arr) {
        return arr[random.nextInt(arr.length)];
    }

    @FunctionalInterface
    private interface CopySupplier {
        NotifCopy get();
    }

    private record NotifCopy(String title, String body) {}
}