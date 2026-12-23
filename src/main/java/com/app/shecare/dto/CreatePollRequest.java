package com.app.shecare.dto;

import lombok.Data;
import java.util.List;

@Data
public class CreatePollRequest {
    private String question;
    private List<String> options;      // 2 to 6 unique options
    private Integer durationHours;     // optional (defaults to 24h, max 168h / 7 days)
    private String category;
    private boolean anonymous;
    private List<String> hashtags;
}