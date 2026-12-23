package com.app.shecare.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

@Service
@Slf4j
public class SmsService {

    @Value("${fast2sms.api-key:}")
    private String apiKey;

    private final RestTemplate restTemplate = new RestTemplate();

    @Async("notificationExecutor")
    public void sendOtp(String phone, String otp) {
        if (apiKey == null || apiKey.isBlank()) {
            log.warn("Fast2SMS API key missing Ã¢â‚¬â€ OTP SMS skipped");
            return;
        }

        String url = "https://www.fast2sms.com/dev/bulkV2";

        HttpHeaders headers = new HttpHeaders();
        headers.set("authorization", apiKey);
        headers.setContentType(MediaType.APPLICATION_JSON);

        Map<String, Object> body = new HashMap<>();
        body.put("route", "q");
        body.put("message", "Your SheCare OTP is " + otp);
        body.put("numbers", phone);

        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

        try {
            restTemplate.postForObject(url, request, String.class);
            log.info("OTP SMS sent to {}", phone);
        } catch (Exception e) {
            log.error("Failed to send OTP SMS to {}: {}", phone, e.getMessage());
        }
    }
}