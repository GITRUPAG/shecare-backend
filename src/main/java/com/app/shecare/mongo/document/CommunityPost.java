package com.app.shecare.mongo.document;

import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.List;

@Document(collection = "community_posts")
@CompoundIndexes({
    @CompoundIndex(name = "category_created_idx", def = "{'category': 1, 'createdAt': -1}"),
    @CompoundIndex(name = "score_created_idx",    def = "{'score': -1, 'createdAt': -1}"),
    @CompoundIndex(name = "created_desc_idx",     def = "{'createdAt': -1}"),
    @CompoundIndex(name = "user_created_idx",     def = "{'userId': 1, 'createdAt': -1}")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CommunityPost {

    @Id
    private String id;

    // user reference
    private Long userId;

    private String username;

    private boolean anonymous;

    // post content
    private String content;

    // images / videos stored in Cloudinary
    private List<String> mediaUrls;

    private String mediaType; // IMAGE or VIDEO

    // hashtags
    @Indexed
    private List<String> hashtags;

    // category
    @Indexed
    private String category;

    // counters
    private int likeCount;

    private int commentCount;

    private int repostCount;

    private int score;

    // pinned comment (managed by post owner)
    private String pinnedCommentId;

    // polls (null/false for regular posts)
    private boolean poll;

    private String pollQuestion;

    private List<PollOption> pollOptions;

    private LocalDateTime pollExpiresAt;

    private LocalDateTime createdAt;

    private LocalDateTime editedAt;

    // per-user response state (not persisted in MongoDB)
    @Transient
    private boolean liked;

    @Transient
    private boolean saved;

    @Transient
    private String userVotedOptionId;
}