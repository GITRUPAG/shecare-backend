package com.app.shecare.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.app.shecare.dto.SosRequest;
import com.app.shecare.dto.SosResponse;
import com.app.shecare.entity.EmergencyContact;
import com.app.shecare.entity.SosAlert;
import com.app.shecare.entity.SosAlertContact;
import com.app.shecare.entity.SosStatus;
import com.app.shecare.entity.User;
import com.app.shecare.exception.ResourceNotFoundException;
import com.app.shecare.exception.ValidationException;
import com.app.shecare.repository.EmergencyContactRepository;
import com.app.shecare.repository.SosAlertContactRepository;
import com.app.shecare.repository.SosAlertRepository;
import com.app.shecare.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class SosService {

    private final SosAlertRepository sosAlertRepo;
    private final SosAlertContactRepository sosAlertContactRepo;
    private final EmergencyContactRepository contactRepo;
    private final UserRepository userRepo;
    private final NotificationService notificationService;
    private final EmailService emailService;
    private final SmsWhatsappService smsWhatsappService;

    @Transactional
    public SosResponse triggerSOS(Long userId, SosRequest request) {
        log.info("🚨 SOS triggered request received for userId: {}", userId);

        // 1. Get user
        User user = userRepo.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        log.info("👤 User found: {}", user.getUsername());

        // 2. Get emergency contacts
        List<EmergencyContact> contacts = contactRepo
                .findByUserIdAndIsActiveTrue(user.getId());

        log.info("📞 Total emergency contacts found: {}", contacts.size());

        if (contacts.isEmpty()) {
            log.warn("⚠️ No emergency contacts found for user {}", userId);
            throw new ValidationException(
                "No emergency contacts found. Please add at least one."
            );
        }

        // 3. Save SOS alert
        SosAlert alert = SosAlert.builder()
                .user(user)
                .latitude(request.getLatitude())
                .longitude(request.getLongitude())
                .batteryLevel(request.getBatteryLevel())
                .voiceMessage(request.getVoiceMessage())
                .status(SosStatus.TRIGGERED)
                .build();

        SosAlert savedAlert = sosAlertRepo.save(alert);
        log.info("💾 SOS alert saved with ID: {}", savedAlert.getId());

        // 4. Build maps link
        String mapsLink;
        if (request.getLatitude() != null && request.getLongitude() != null) {
            mapsLink = String.format("https://maps.google.com/?q=%s,%s",
                    request.getLatitude(), request.getLongitude());
        } else {
            mapsLink = "⚠️ Location is turned off on the user's device";
        }
        log.info("📍 Maps link: {}", mapsLink);

        // 5. Notify all contacts via Email, SMS/WhatsApp, and FCM
        List<SosAlertContact> notifiedList = contacts.stream().map(contact -> {
            log.info("➡️ Processing contact: {}", contact.getName());
            log.info("   📧 Email: {}", contact.getEmail());
            log.info("   📞 Phone: {}", contact.getPhone());
            log.info("   📱 LinkedUserId: {}", contact.getLinkedUserId());

            boolean emailSent = false;
            boolean smsSent = false;

            // ── 1. Email ──────────────────────────────
            if (contact.getEmail() != null && !contact.getEmail().isBlank()) {
                try {
                    log.info("📧 Attempting email to {}", contact.getEmail());
                    emailService.sendSosAlertEmail(
                        contact.getEmail(),
                        contact.getName(),
                        user.getUsername(),
                        request.getVoiceMessage(),
                        mapsLink,
                        request.getBatteryLevel(),
                        request.getTimestamp()
                    );
                    emailSent = true;
                    log.info("✅ Email triggered successfully for {}", contact.getEmail());
                } catch (Exception e) {
                    log.error("❌ Email failed for {}: {}", contact.getEmail(), e.getMessage());
                }
            } else {
                log.warn("⚠️ No email found for contact {}", contact.getName());
            }

            // ── 2. SMS & WhatsApp ─────────────────────
            if (contact.getPhone() != null && !contact.getPhone().isBlank()) {
                boolean smsOk = smsWhatsappService.sendSosSms(
                    contact.getPhone(),
                    user.getUsername(),
                    mapsLink,
                    request.getVoiceMessage()
                );
                boolean waOk = smsWhatsappService.sendSosWhatsApp(
                    contact.getPhone(),
                    user.getUsername(),
                    mapsLink,
                    request.getVoiceMessage()
                );
                smsSent = smsOk || waOk;
            } else {
                log.warn("⚠️ No phone number found for contact {}", contact.getName());
            }

            // ── 3. FCM Push + In-App Notification (bypasses quiet hours) ──
            if (contact.getLinkedUserId() != null) {
                try {
                    notificationService.sendToUser(
                        contact.getLinkedUserId(),
                        "🚨 SOS Alert — " + user.getUsername() + " needs help!",
                        "Tap to see her location: " + mapsLink,
                        "SOS_ALERT",
                        "SosAlert",
                        String.valueOf(savedAlert.getId())
                    );
                    log.info("✅ SOS push & in-app notification sent to linkedUserId {}", contact.getLinkedUserId());
                } catch (Exception e) {
                    log.error("❌ SOS push failed for linkedUserId {}: {}", contact.getLinkedUserId(), e.getMessage());
                }
            } else {
                log.warn("⚠️ Contact not linked to app user");
            }

            return SosAlertContact.builder()
                    .sosAlert(savedAlert)
                    .contact(contact)
                    .emailSent(emailSent)
                    .smsSent(smsSent)
                    .notifiedAt(LocalDateTime.now())
                    .build();

        }).collect(Collectors.toList());

        sosAlertContactRepo.saveAll(notifiedList);

        // 6. Update status
        savedAlert.setStatus(SosStatus.NOTIFIED);
        sosAlertRepo.save(savedAlert);

        log.warn("🚨 SOS completed — user: {} — {} contacts processed",
                user.getUsername(), contacts.size());

        return SosResponse.builder()
                .alertId(savedAlert.getId())
                .status("NOTIFIED")
                .contactsNotified(contacts.size())
                .triggeredAt(savedAlert.getTriggeredAt())
                .build();
    }

    public List<SosAlert> getSosHistory(Long userId) {
        return sosAlertRepo.findByUserIdOrderByTriggeredAtDesc(userId);
    }
}