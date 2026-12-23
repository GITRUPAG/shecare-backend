package com.app.shecare.service;

import com.app.shecare.dto.ai.PeriodDatesRequest;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

@Service
@RequiredArgsConstructor
public class AiService {

    private final WebClient webClient;

    public JsonNode predictFromDates(@Valid PeriodDatesRequest request) {

        return webClient.post()
                .uri("/predict/from-dates")
                .bodyValue(request)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .timeout(Duration.ofSeconds(20))
                .block();
    }
}
