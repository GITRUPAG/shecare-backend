package com.app.shecare.mongo.document;

import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PollOption {
    private String id;       // e.g. "opt-0", "opt-1"
    private String text;
    private int voteCount;
}