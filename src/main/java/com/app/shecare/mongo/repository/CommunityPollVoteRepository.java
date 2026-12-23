package com.app.shecare.mongo.repository;

import com.app.shecare.mongo.document.CommunityPollVote;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;
import java.util.List;

public interface CommunityPollVoteRepository extends MongoRepository<CommunityPollVote, String> {
    Optional<CommunityPollVote> findByPostIdAndUserId(String postId, Long userId);
    void deleteByPostId(String postId);

    List<CommunityPollVote> findByUserIdAndPostIdIn(Long userId, List<String> postIds);
}