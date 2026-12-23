package com.app.shecare.service;

import com.app.shecare.dto.CommentRequest;
import com.app.shecare.dto.CreatePollRequest;
import com.app.shecare.dto.CreatePostRequest;
import com.app.shecare.entity.User;
import com.app.shecare.exception.ResourceNotFoundException;
import com.app.shecare.exception.ValidationException;
import com.app.shecare.mongo.document.CommunityBookmark;
import com.app.shecare.mongo.document.CommunityComment;
import com.app.shecare.mongo.document.CommunityLike;
import com.app.shecare.mongo.document.CommunityPollVote;
import com.app.shecare.mongo.document.CommunityPost;
import com.app.shecare.mongo.document.CommunityReport;
import com.app.shecare.mongo.document.CommunityRepost;
import com.app.shecare.mongo.document.PollOption;
import com.app.shecare.mongo.repository.CommunityBookmarkRepository;
import com.app.shecare.mongo.repository.CommunityCommentRepository;
import com.app.shecare.mongo.repository.CommunityLikeRepository;
import com.app.shecare.mongo.repository.CommunityPollVoteRepository;
import com.app.shecare.mongo.repository.CommunityPostRepository;
import com.app.shecare.mongo.repository.CommunityReportRepository;
import com.app.shecare.mongo.repository.CommunityRepostRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class CommunityService {

    private final CommunityPostRepository postRepository;
    private final CommunityLikeRepository likeRepository;
    private final CommunityCommentRepository commentRepository;
    private final CommunityReportRepository reportRepository;
    private final CommunityRepostRepository repostRepository;
    private final CommunityBookmarkRepository bookmarkRepository;
    private final CommunityPollVoteRepository pollVoteRepository;
    private final MongoTemplate mongoTemplate;
    private final CloudinaryService cloudinaryService;
    private final NotificationService notificationService;

    private static final int PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_POST_LENGTH = 2000;
    private static final int MAX_COMMENT_LENGTH = 1000;
    private static final int MIN_POLL_OPTIONS = 2;
    private static final int MAX_POLL_OPTIONS = 6;
    private static final int DEFAULT_POLL_HOURS = 24;
    private static final int MAX_POLL_HOURS = 168; // 7 days

    private static final Pattern CRITICAL_HARM_PATTERN = Pattern.compile(
            "\\b("
                    + "suicide|kill myself|end my life|want to die|self[- ]?harm|cut myself|overdose|"
                    + "kill you|murder|i will kill|go die|drop dead|hang yourself|shoot yourself"
                    + ")\\b",
            Pattern.CASE_INSENSITIVE
    );

    // ─── Validation & Safety ───────────────────────────────────────────────────

    private void validateContentSafety(User user, String content, String context) {
        if (content == null || content.isBlank()) {
            return;
        }

        if (CRITICAL_HARM_PATTERN.matcher(content).find()) {
            reportRepository.save(
                    CommunityReport.builder()
                            .reportedBy(user.getId())
                            .reason("Safety filter detected harmful/self-harm content in " + context)
                            .createdAt(LocalDateTime.now())
                            .build()
            );
            throw new ValidationException(
                    "Content blocked due to harmful or self-harm language. "
                            + "If you are in distress, please reach out for help (India: Tele-MANAS 14416 or Kiran 1800-599-0019)."
            );
        }
    }

    private void requireNonBlank(String value, String fieldName, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(fieldName + " cannot be empty");
        }
        if (value.length() > maxLength) {
            throw new ValidationException(fieldName + " exceeds max length of " + maxLength + " characters");
        }
    }

    private Pageable buildPageable(int page) {
        int safePage = Math.max(0, page);
        return PageRequest.of(safePage, Math.min(PAGE_SIZE, MAX_PAGE_SIZE));
    }

    private String displayName(User user, boolean anonymous) {
        return anonymous ? "Someone" : user.getUsername();
    }

    private List<String> sanitizeHashtags(List<String> hashtags) {
        if (hashtags == null || hashtags.isEmpty()) {
            return new ArrayList<>();
        }
        Set<String> clean = new LinkedHashSet<>();
        for (String tag : hashtags) {
            if (tag == null) continue;
            String normalized = tag.trim().toLowerCase().replaceAll("^#+", "");
            if (!normalized.isBlank() && normalized.length() <= 40) {
                clean.add(normalized);
            }
            if (clean.size() >= 10) break;
        }
        return new ArrayList<>(clean);
    }

    private List<CommunityPost> enrichPostsForUser(List<CommunityPost> posts, User user) {
        if (posts == null || posts.isEmpty() || user == null) {
            return posts;
        }

        List<String> postIds = posts.stream()
                .map(CommunityPost::getId)
                .toList();

        Long userId = user.getId();

        Set<String> likedIds = likeRepository.findByUserIdAndPostIdIn(userId, postIds).stream()
                .map(CommunityLike::getPostId)
                .collect(Collectors.toSet());

        Set<String> savedIds = bookmarkRepository.findByUserIdAndPostIdIn(userId, postIds).stream()
                .map(CommunityBookmark::getPostId)
                .collect(Collectors.toSet());

        Map<String, String> voteMap = pollVoteRepository.findByUserIdAndPostIdIn(userId, postIds).stream()
                .collect(Collectors.toMap(
                        CommunityPollVote::getPostId,
                        CommunityPollVote::getOptionId,
                        (existing, replacement) -> replacement
                ));

        for (CommunityPost post : posts) {
            post.setLiked(likedIds.contains(post.getId()));
            post.setSaved(savedIds.contains(post.getId()));
            post.setUserVotedOptionId(voteMap.get(post.getId()));
        }

        return posts;
    }

    // ─── Posts ─────────────────────────────────────────────────────────────────

    public CommunityPost createPost(User user, CreatePostRequest request, MultipartFile file) {
        requireNonBlank(request.getContent(), "Post content", MAX_POST_LENGTH);
        requireNonBlank(request.getCategory(), "Category", 50);
        validateContentSafety(user, request.getContent(), "post");

        String mediaUrl = null;
        String mediaType = null;

        if (file != null && !file.isEmpty()) {
            mediaUrl = cloudinaryService.uploadImage(file);
            String contentType = file.getContentType();
            mediaType = (contentType != null && contentType.startsWith("video")) ? "VIDEO" : "IMAGE";
        }

        CommunityPost post = CommunityPost.builder()
                .userId(user.getId())
                .username(user.getUsername())
                .anonymous(request.isAnonymous())
                .content(request.getContent().trim())
                .hashtags(sanitizeHashtags(request.getHashtags()))
                .category(request.getCategory().trim())
                .mediaUrls(mediaUrl != null ? List.of(mediaUrl) : null)
                .mediaType(mediaType)
                .createdAt(LocalDateTime.now())
                .likeCount(0)
                .commentCount(0)
                .repostCount(0)
                .score(0)
                .poll(false)
                .build();

        return postRepository.save(post);
    }

    // ─── Polls ─────────────────────────────────────────────────────────────────

    public CommunityPost createPoll(User user, CreatePollRequest request) {
        requireNonBlank(request.getQuestion(), "Poll question", 500);
        requireNonBlank(request.getCategory(), "Category", 50);
        validateContentSafety(user, request.getQuestion(), "poll");

        if (request.getOptions() == null || request.getOptions().size() < MIN_POLL_OPTIONS) {
            throw new ValidationException("A poll must have at least " + MIN_POLL_OPTIONS + " options");
        }
        if (request.getOptions().size() > MAX_POLL_OPTIONS) {
            throw new ValidationException("A poll cannot have more than " + MAX_POLL_OPTIONS + " options");
        }

        Set<String> seen = new LinkedHashSet<>();
        List<PollOption> options = new ArrayList<>();
        int index = 0;

        for (String raw : request.getOptions()) {
            requireNonBlank(raw, "Poll option", 120);
            String trimmed = raw.trim();
            validateContentSafety(user, trimmed, "poll option");

            if (!seen.add(trimmed.toLowerCase())) {
                throw new ValidationException("Duplicate poll option: " + trimmed);
            }

            options.add(PollOption.builder()
                    .id("opt-" + index++)
                    .text(trimmed)
                    .voteCount(0)
                    .build());
        }

        int hours = (request.getDurationHours() == null || request.getDurationHours() <= 0)
                ? DEFAULT_POLL_HOURS
                : Math.min(request.getDurationHours(), MAX_POLL_HOURS);

        CommunityPost pollPost = CommunityPost.builder()
                .userId(user.getId())
                .username(user.getUsername())
                .anonymous(request.isAnonymous())
                .content(request.getQuestion().trim())
                .hashtags(sanitizeHashtags(request.getHashtags()))
                .category(request.getCategory().trim())
                .createdAt(LocalDateTime.now())
                .likeCount(0)
                .commentCount(0)
                .repostCount(0)
                .score(0)
                .poll(true)
                .pollQuestion(request.getQuestion().trim())
                .pollOptions(options)
                .pollExpiresAt(LocalDateTime.now().plusHours(hours))
                .build();

        return postRepository.save(pollPost);
    }

    public CommunityPost votePoll(User user, String postId, String optionId) {
        CommunityPost post = getPostById(postId);

        if (!post.isPoll() || post.getPollOptions() == null) {
            throw new ValidationException("This post is not a poll");
        }
        if (post.getPollExpiresAt() != null && LocalDateTime.now().isAfter(post.getPollExpiresAt())) {
            throw new ValidationException("This poll has ended");
        }

        boolean validOption = post.getPollOptions().stream()
                .anyMatch(o -> o.getId().equals(optionId));
        if (!validOption) {
            throw new ValidationException("Invalid poll option");
        }

        var existingVoteOpt = pollVoteRepository.findByPostIdAndUserId(postId, user.getId());

        if (existingVoteOpt.isPresent()) {
            CommunityPollVote existingVote = existingVoteOpt.get();

            if (existingVote.getOptionId().equals(optionId)) {
                return enrichPostsForUser(List.of(post), user).get(0);
            }

            String oldOptionId = existingVote.getOptionId();
            adjustPollOptionCount(postId, oldOptionId, -1);
            adjustPollOptionCount(postId, optionId, 1);

            existingVote.setOptionId(optionId);
            existingVote.setVotedAt(LocalDateTime.now());
            pollVoteRepository.save(existingVote);
        } else {
            pollVoteRepository.save(
                    CommunityPollVote.builder()
                            .postId(postId)
                            .userId(user.getId())
                            .optionId(optionId)
                            .votedAt(LocalDateTime.now())
                            .build()
            );
            adjustPollOptionCount(postId, optionId, 1);
            adjustPostScore(postId, 1);
        }

        return enrichPostsForUser(List.of(getPostById(postId)), user).get(0);
    }

    private void adjustPollOptionCount(String postId, String optionId, int delta) {
        Query query = Query.query(
                Criteria.where("_id").is(postId)
                        .and("pollOptions.id").is(optionId)
        );
        Update update = new Update().inc("pollOptions.$.voteCount", delta);
        mongoTemplate.updateFirst(query, update, CommunityPost.class);
    }

    private void adjustPostScore(String postId, int delta) {
        Query query = Query.query(Criteria.where("_id").is(postId));
        Update update = new Update().inc("score", delta);
        mongoTemplate.updateFirst(query, update, CommunityPost.class);
    }

    // ─── Feed & Lookup ─────────────────────────────────────────────────────────

    public List<CommunityPost> getFeed(User user, String category, String hashtag, int page) {
        Pageable pageable = buildPageable(page);
        List<CommunityPost> posts;

        if (category != null && !category.isBlank()) {
            posts = postRepository.findByCategoryOrderByCreatedAtDesc(category.trim(), pageable);
        } else if (hashtag != null && !hashtag.isBlank()) {
            String normalized = hashtag.trim().toLowerCase().replaceAll("^#+", "");
            posts = postRepository.findByHashtagsContainingOrderByCreatedAtDesc(normalized, pageable);
        } else {
            posts = postRepository.findAllByOrderByCreatedAtDesc(pageable);
        }

        return enrichPostsForUser(posts, user);
    }

    public CommunityPost getPostById(String postId) {
        return postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Post not found"));
    }

    public CommunityPost getPostById(User user, String postId) {
        CommunityPost post = getPostById(postId);
        return enrichPostsForUser(List.of(post), user).get(0);
    }

    // ─── Likes ─────────────────────────────────────────────────────────────────

    public String likePost(User user, String postId) {
        CommunityPost post = getPostById(postId);

        var existingLike = likeRepository.findByPostIdAndUserId(postId, user.getId());

        if (existingLike.isPresent()) {
            likeRepository.delete(existingLike.get());
            post.setLikeCount(Math.max(0, post.getLikeCount() - 1));
            post.setScore(Math.max(0, post.getScore() - 3));
            postRepository.save(post);
            return "Post unliked";
        } else {
            likeRepository.save(
                    CommunityLike.builder()
                            .postId(postId)
                            .userId(user.getId())
                            .createdAt(LocalDateTime.now())
                            .build()
            );
            post.setLikeCount(post.getLikeCount() + 1);
            post.setScore(post.getScore() + 3);
            postRepository.save(post);

            if (post.getUserId() != null && post.getUserId() > 0 && !post.getUserId().equals(user.getId())) {
                notificationService.sendToUser(
                        post.getUserId(),
                        "Someone vibed with your post ✨",
                        user.getUsername() + " just showed love on your SheCare Circle post 💜",
                        "COMMUNITY_LIKE",
                        "Community",
                        postId
                );
            }

            return "Post liked";
        }
    }

    // ─── Comments & Pinning ────────────────────────────────────────────────────

    public CommunityComment addComment(User user, String postId, CommentRequest request) {
        requireNonBlank(request.getContent(), "Comment", MAX_COMMENT_LENGTH);
        validateContentSafety(user, request.getContent(), "comment");

        CommunityPost post = getPostById(postId);

        CommunityComment saved = commentRepository.save(
                CommunityComment.builder()
                        .postId(postId)
                        .userId(user.getId())
                        .username(user.getUsername())
                        .anonymous(request.isAnonymous())
                        .content(request.getContent().trim())
                        .parentCommentId(null)
                        .pinned(false)
                        .createdAt(LocalDateTime.now())
                        .build()
        );

        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(postId)),
                new Update().inc("commentCount", 1).inc("score", 2),
                CommunityPost.class
        );

        if (post.getUserId() != null && post.getUserId() > 0 && !post.getUserId().equals(user.getId())) {
            String actor = displayName(user, request.isAnonymous());
            notificationService.sendToUser(
                    post.getUserId(),
                    "New tea on your post 💬",
                    actor + " dropped a comment on your post",
                    "COMMUNITY_COMMENT",
                    "Community",
                    postId
            );
        }

        return saved;
    }

    public CommunityComment replyToComment(User user, String commentId, CommentRequest request) {
        requireNonBlank(request.getContent(), "Reply", MAX_COMMENT_LENGTH);
        validateContentSafety(user, request.getContent(), "reply");

        CommunityComment parent = commentRepository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Comment not found"));

        CommunityComment saved = commentRepository.save(
                CommunityComment.builder()
                        .postId(parent.getPostId())
                        .userId(user.getId())
                        .username(user.getUsername())
                        .anonymous(request.isAnonymous())
                        .content(request.getContent().trim())
                        .parentCommentId(commentId)
                        .pinned(false)
                        .createdAt(LocalDateTime.now())
                        .build()
        );

        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(parent.getPostId())),
                new Update().inc("commentCount", 1).inc("score", 1),
                CommunityPost.class
        );

        if (parent.getUserId() != null && parent.getUserId() > 0 && !parent.getUserId().equals(user.getId())) {
            String actor = displayName(user, request.isAnonymous());
            notificationService.sendToUser(
                    parent.getUserId(),
                    "New reply ↩️",
                    actor + " replied to your comment",
                    "COMMUNITY_REPLY",
                    "Community",
                    parent.getPostId()
            );
        }

        return saved;
    }

    public CommunityComment pinComment(User user, String postId, String commentId) {
        CommunityPost post = getPostById(postId);

        if (!post.getUserId().equals(user.getId())) {
            throw new ValidationException("Only the post owner can pin a comment");
        }

        CommunityComment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Comment not found"));

        if (!comment.getPostId().equals(postId)) {
            throw new ValidationException("Comment does not belong to this post");
        }
        if (comment.getParentCommentId() != null) {
            throw new ValidationException("Only top-level comments can be pinned");
        }

        if (post.getPinnedCommentId() != null && !post.getPinnedCommentId().equals(commentId)) {
            commentRepository.findById(post.getPinnedCommentId()).ifPresent(prev -> {
                prev.setPinned(false);
                commentRepository.save(prev);
            });
        }

        comment.setPinned(true);
        CommunityComment saved = commentRepository.save(comment);

        post.setPinnedCommentId(commentId);
        postRepository.save(post);

        return saved;
    }

    public String unpinComment(User user, String postId, String commentId) {
        CommunityPost post = getPostById(postId);

        if (!post.getUserId().equals(user.getId())) {
            throw new ValidationException("Only the post owner can unpin a comment");
        }

        CommunityComment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Comment not found"));

        if (!comment.getPostId().equals(postId)) {
            throw new ValidationException("Comment does not belong to this post");
        }

        comment.setPinned(false);
        commentRepository.save(comment);

        if (commentId.equals(post.getPinnedCommentId())) {
            post.setPinnedCommentId(null);
            postRepository.save(post);
        }

        return "Comment unpinned";
    }

    public List<CommunityComment> getComments(String postId) {
        List<CommunityComment> comments = commentRepository.findByPostIdOrderByCreatedAtDesc(postId);
        comments.sort((a, b) -> Boolean.compare(b.isPinned(), a.isPinned()));
        return comments;
    }

    // ─── Other Community Actions ───────────────────────────────────────────────

    public List<CommunityPost> getMyPosts(User user) {
        List<CommunityPost> posts = postRepository.findByUserId(user.getId());
        return enrichPostsForUser(posts, user);
    }

    public List<CommunityPost> searchByHashtag(User user, String hashtag) {
        if (hashtag == null || hashtag.isBlank()) {
            return List.of();
        }
        String normalized = hashtag.trim().toLowerCase().replaceAll("^#+", "");
        List<CommunityPost> posts = postRepository.findByHashtagsContainingOrderByCreatedAtDesc(normalized);
        return enrichPostsForUser(posts, user);
    }

    public String reportPost(User user, String postId, String reason) {
        getPostById(postId);
        requireNonBlank(reason, "Report reason", 300);

        reportRepository.save(
                CommunityReport.builder()
                        .postId(postId)
                        .reportedBy(user.getId())
                        .reason(reason.trim())
                        .createdAt(LocalDateTime.now())
                        .build()
        );
        return "Post reported successfully";
    }

    public String repost(User user, String postId) {
        CommunityPost post = getPostById(postId);

        var existing = repostRepository.findByPostIdAndUserId(postId, user.getId());

        if (existing.isPresent()) {
            repostRepository.delete(existing.get());
            post.setRepostCount(Math.max(0, post.getRepostCount() - 1));
            postRepository.save(post);
            return "Repost removed";
        } else {
            repostRepository.save(
                    CommunityRepost.builder()
                            .postId(postId)
                            .userId(user.getId())
                            .createdAt(LocalDateTime.now())
                            .build()
            );
            post.setRepostCount(post.getRepostCount() + 1);
            postRepository.save(post);
            return "Post reposted";
        }
    }

    public String bookmarkPost(User user, String postId) {
        getPostById(postId);

        var existing = bookmarkRepository.findByPostIdAndUserId(postId, user.getId());

        if (existing.isPresent()) {
            bookmarkRepository.delete(existing.get());
            return "Bookmark removed";
        } else {
            bookmarkRepository.save(
                    CommunityBookmark.builder()
                            .postId(postId)
                            .userId(user.getId())
                            .createdAt(LocalDateTime.now())
                            .build()
            );
            return "Post bookmarked";
        }
    }

    public List<CommunityPost> getBookmarks(User user) {
        List<CommunityBookmark> bookmarks = bookmarkRepository.findByUserId(user.getId());
        List<String> postIds = bookmarks.stream()
                .map(CommunityBookmark::getPostId)
                .toList();
        if (postIds.isEmpty()) {
            return List.of();
        }
        List<CommunityPost> posts = postRepository.findAllById(postIds);
        return enrichPostsForUser(posts, user);
    }

    public List<CommunityPost> getTrendingPosts(User user, int page) {
        List<CommunityPost> posts = postRepository.findAllByOrderByScoreDescCreatedAtDesc(buildPageable(page));
        return enrichPostsForUser(posts, user);
    }

    public String deletePost(User user, String postId) {
        CommunityPost post = getPostById(postId);

        if (!post.getUserId().equals(user.getId())) {
            throw new ValidationException("You can only delete your own posts");
        }

        commentRepository.deleteByPostId(postId);
        likeRepository.deleteByPostId(postId);
        repostRepository.deleteByPostId(postId);
        bookmarkRepository.deleteByPostId(postId);
        pollVoteRepository.deleteByPostId(postId);
        postRepository.deleteById(postId);

        return "Post deleted successfully";
    }

    public CommunityPost editPost(
            User user,
            String postId,
            CreatePostRequest request,
            MultipartFile file
    ) {
        CommunityPost post = getPostById(postId);

        if (!post.getUserId().equals(user.getId())) {
            throw new ValidationException("You can only edit your own posts");
        }
        if (post.isPoll()) {
            throw new ValidationException("Poll posts cannot be edited after publishing");
        }

        requireNonBlank(request.getContent(), "Post content", MAX_POST_LENGTH);
        requireNonBlank(request.getCategory(), "Category", 50);
        validateContentSafety(user, request.getContent(), "edit");

        if (file != null && !file.isEmpty()) {
            String mediaUrl = cloudinaryService.uploadImage(file);
            String contentType = file.getContentType();
            String mediaType = (contentType != null && contentType.startsWith("video")) ? "VIDEO" : "IMAGE";
            post.setMediaUrls(List.of(mediaUrl));
            post.setMediaType(mediaType);
        }

        post.setContent(request.getContent().trim());
        post.setCategory(request.getCategory().trim());
        post.setAnonymous(request.isAnonymous());
        post.setHashtags(sanitizeHashtags(request.getHashtags()));
        post.setEditedAt(LocalDateTime.now());

        return postRepository.save(post);
    }
}