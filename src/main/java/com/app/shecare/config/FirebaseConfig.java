package com.app.shecare.config;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;

@Configuration
@Slf4j
public class FirebaseConfig {

    @PostConstruct
    public void initFirebase() {
        log.info("Initializing Firebase...");

        try {
            if (!FirebaseApp.getApps().isEmpty()) {
                log.info("Firebase already initialized.");
                return;
            }

            FirebaseOptions options;
            String serviceAccountJson = System.getenv("FIREBASE_SERVICE_ACCOUNT_JSON");

            if (serviceAccountJson != null && !serviceAccountJson.isBlank()) {
                log.info("Using FIREBASE_SERVICE_ACCOUNT_JSON environment variable.");
                try (InputStream stream = new ByteArrayInputStream(
                        serviceAccountJson.getBytes(StandardCharsets.UTF_8))) {
                    options = FirebaseOptions.builder()
                            .setCredentials(GoogleCredentials.fromStream(stream))
                            .build();
                }
            } else {
                ClassPathResource resource = new ClassPathResource("firebase-service-account.json");
                if (resource.exists()) {
                    log.info("Using classpath firebase-service-account.json.");
                    try (InputStream serviceAccount = resource.getInputStream()) {
                        options = FirebaseOptions.builder()
                                .setCredentials(GoogleCredentials.fromStream(serviceAccount))
                                .build();
                    }
                } else {
                    log.warn("No Firebase env var or service account file found; falling back to Application Default Credentials.");
                    options = FirebaseOptions.builder()
                            .setCredentials(GoogleCredentials.getApplicationDefault())
                            .build();
                }
            }

            FirebaseApp.initializeApp(options);
            log.info("Firebase initialized successfully. Active apps: {}", FirebaseApp.getApps().size());

        } catch (IOException e) {
            log.error("Firebase initialization failed due to credential I/O error: {}", e.getMessage());
        } catch (Exception e) {
            log.error("Firebase initialization failed.", e);
        }
    }
}