package com.app.shecare.mongo.document;

import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "community_comments")
@CompoundIndex(name = "post_pinned_created_idx", def = "{'postId': 1, 'pinned': -1, 'createdAt': -1}")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CommunityComment {

    @Id
    private String id;

    // post reference
    @Indexed
    private String postId;

    // user info
    private Long userId;

    private String username;

    private boolean anonymous;

    // comment text
    private String content;

    // reply feature
    private String parentCommentId;

    // pinned by post owner
    private boolean pinned;

    @CreatedDate
    private LocalDateTime createdAt;
}