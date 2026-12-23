package com.app.shecare.controller;

import java.security.Principal;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.app.shecare.dto.AuthResponse;
import com.app.shecare.dto.ChangePasswordRequest;
import com.app.shecare.dto.LoginRequest;
import com.app.shecare.entity.User;
import com.app.shecare.exception.ResourceNotFoundException;
import com.app.shecare.repository.UserRepository;
import com.app.shecare.service.OtpService;
import com.app.shecare.service.SmsService;
import com.app.shecare.service.UserService;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseToken;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;
    private final OtpService otpService;
    private final SmsService smsService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody User request) {
        try {
            String result = userService.register(request);
            return ResponseEntity.ok(Map.of("message", result));
        } catch (RuntimeException e) {
            return ResponseEntity.status(400)
                    .body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request) {
        try {
            AuthResponse response = userService.login(
                    request.getIdentifier(),
                    request.getPassword()
            );
            return ResponseEntity.ok(response);
        } catch (RuntimeException e) {
            return ResponseEntity.status(401)
                    .body(Map.of("message", e.getMessage() != null
                            ? e.getMessage()
                            : "Invalid credentials"));
        }
    }

    @PostMapping("/google")
    public ResponseEntity<?> googleLogin(@RequestBody Map<String, String> body) {

        System.out.println("🔐 Google login attempt received");

        String firebaseToken = body.get("token");

        if (firebaseToken == null || firebaseToken.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Firebase token is required"));
        }

        System.out.println("Token received, length: " + firebaseToken.length());
        System.out.println("Firebase apps initialized: " + com.google.firebase.FirebaseApp.getApps().size());

        try {
            System.out.println("Verifying Firebase token...");
            FirebaseToken decoded = FirebaseAuth.getInstance().verifyIdToken(firebaseToken);

            String email    = decoded.getEmail();
            String name     = decoded.getName();
            String googleId = decoded.getUid();
            String picture  = decoded.getPicture();

            System.out.println("✅ Token verified for email: " + email);

            AuthResponse response = userService.googleLogin(email, name, googleId, picture);
            System.out.println("✅ Google login successful for: " + email);

            return ResponseEntity.ok(response);

        } catch (FirebaseAuthException e) {
            System.out.println("❌ FirebaseAuthException: " + e.getMessage());
            return ResponseEntity.status(401)
                    .body(Map.of("message", "Invalid or expired Google token"));

        } catch (Exception e) {
            System.out.println("❌ Unexpected exception: " + e.getClass().getName());
            System.out.println("❌ Message: " + e.getMessage());
            e.printStackTrace();
            return ResponseEntity.status(500)
                    .body(Map.of("message", e.getMessage() != null
                            ? e.getMessage() : "Internal server error"));
        }
    }

    @PostMapping("/send-otp")
    public ResponseEntity<?> sendOtp(@RequestBody Map<String, String> body) {

        String phone = body.get("phone");

        if (phone == null || phone.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Phone number is required"));
        }

        String otp = otpService.generateOtp(phone);
        smsService.sendOtp(phone, otp);

        return ResponseEntity.ok(Map.of("message", "OTP sent successfully"));
    }

    @PostMapping("/verify-otp")
    public ResponseEntity<?> verifyOtp(@RequestBody Map<String, String> body) {

        String phone = body.get("phone");
        String otp   = body.get("otp");

        if (phone == null || otp == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Phone and OTP required"));
        }

        boolean valid = otpService.verifyOtp(phone, otp);

        if (!valid) {
            return ResponseEntity.status(401)
                    .body(Map.of("message", "Invalid or expired OTP"));
        }

        AuthResponse response = userService.otpLogin(phone);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/change-password")
    public ResponseEntity<?> changePassword(
            @RequestBody ChangePasswordRequest request,
            Principal principal) {

        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Unauthorized. Please log in again."));
        }

        String newPassword = request.getNewPassword();
        if (newPassword == null || newPassword.length() < 8) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "New password must be at least 8 characters long."));
        }

        User user = userRepository.findByEmail(principal.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        // Regular email/password user: verify current password
        if (user.getPassword() != null && !user.getPassword().isBlank()) {
            if (request.getCurrentPassword() == null || request.getCurrentPassword().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("message", "Current password is required."));
            }
            if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body(Map.of("message", "Current password is incorrect."));
            }
            if (passwordEncoder.matches(newPassword, user.getPassword())) {
                return ResponseEntity.badRequest()
                        .body(Map.of("message", "New password must be different from the current password."));
            }
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        return ResponseEntity.ok(Map.of(
                "message", "Password updated successfully."
        ));
    }
}