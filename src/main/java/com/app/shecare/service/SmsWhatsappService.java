package com.app.shecare.service;

import com.twilio.Twilio;
import com.twilio.rest.api.v2010.account.Message;
import com.twilio.type.PhoneNumber;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class SmsWhatsappService {

    @Value("${twilio.account-sid:}")
    private String accountSid;

    @Value("${twilio.auth-token:}")
    private String authToken;

    @Value("${twilio.sms-from:}")
    private String smsFrom;

    @Value("${twilio.whatsapp-from:}")
    private String whatsappFrom;

    private boolean enabled = false;

    @PostConstruct
    public void init() {
        if (accountSid != null && !accountSid.isBlank() && authToken != null && !authToken.isBlank()) {
            Twilio.init(accountSid, authToken);
            enabled = true;
            log.info("✅ Twilio SMS/WhatsApp initialized");
        } else {
            log.warn("⚠️ Twilio credentials missing — SMS/WhatsApp SOS disabled");
        }
    }

    public boolean sendSosSms(String toPhone, String userName, String mapsLink, String voiceMessage) {
        if (!enabled || smsFrom == null || smsFrom.isBlank()) return false;

        String normalized = normalizePhone(toPhone);
        if (normalized == null) return false;

        String body = buildSosMessage(userName, mapsLink, voiceMessage);

        try {
            Message.creator(
                    new PhoneNumber(normalized),
                    new PhoneNumber(smsFrom),
                    body
            ).create();
            log.info("✅ SOS SMS sent to {}", normalized);
            return true;
        } catch (Exception e) {
            log.error("❌ SOS SMS failed for {}: {}", normalized, e.getMessage());
            return false;
        }
    }

    public boolean sendSosWhatsApp(String toPhone, String userName, String mapsLink, String voiceMessage) {
        if (!enabled || whatsappFrom == null || whatsappFrom.isBlank()) return false;

        String normalized = normalizePhone(toPhone);
        if (normalized == null) return false;

        String body = buildSosMessage(userName, mapsLink, voiceMessage);

        try {
            Message.creator(
                    new PhoneNumber("whatsapp:" + normalized),
                    new PhoneNumber(whatsappFrom),
                    body
            ).create();
            log.info("✅ SOS WhatsApp sent to {}", normalized);
            return true;
        } catch (Exception e) {
            log.error("❌ SOS WhatsApp failed for {}: {}", normalized, e.getMessage());
            return false;
        }
    }

    private String buildSosMessage(String userName, String mapsLink, String voiceMessage) {
        String note = (voiceMessage != null && !voiceMessage.isBlank())
                ? "\nMessage: " + voiceMessage
                : "";
        return "🚨 SOS ALERT from " + userName + "!\n"
                + "She may need immediate help."
                + note
                + "\nLocation: " + mapsLink;
    }

    private String normalizePhone(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String digits = raw.replaceAll("[^0-9+]", "");
        if (digits.startsWith("+")) return digits;
        if (digits.length() == 10) return "+91" + digits; // Default India
        return "+" + digits;
    }
}