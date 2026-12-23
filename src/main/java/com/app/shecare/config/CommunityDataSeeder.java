package com.app.shecare.config;

import com.app.shecare.mongo.document.CommunityPost;
import com.app.shecare.mongo.document.PollOption;
import com.app.shecare.mongo.repository.CommunityPostRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class CommunityDataSeeder implements CommandLineRunner {

    private final CommunityPostRepository postRepository;

    @Override
    public void run(String... args) {
        try {
            if (!postRepository.findByUserId(0L).isEmpty()) {
                return; // Official SheCare Team starter posts already seeded
            }

            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

            List<CommunityPost> starterPosts = List.of(
                CommunityPost.builder()
                    .userId(0L)
                    .username("SheCare Team")
                    .anonymous(false)
                    .content("Welcome to SheCare Circle!\nThis is your safe, judgment-free space to vent, ask questions, vote on polls, and hype each other up. Use Anonymous mode anytime you want extra privacy.")
                    .category("mental")
                    .hashtags(List.of("welcome", "selfcare"))
                    .likeCount(14)
                    .commentCount(0)
                    .repostCount(2)
                    .score(42)
                    .poll(false)
                    .createdAt(now.minusHours(2))
                    .build(),

                CommunityPost.builder()
                    .userId(0L)
                    .username("SheCare Team")
                    .anonymous(false)
                    .content("What's your go-to safety habit when heading home late?")
                    .pollQuestion("What's your go-to safety habit when heading home late?")
                    .poll(true)
                    .pollOptions(List.of(
                        PollOption.builder().id("opt-0").text("Share live location with a friend").voteCount(18).build(),
                        PollOption.builder().id("opt-1").text("Stay on a phone call").voteCount(11).build(),
                        PollOption.builder().id("opt-2").text("Turn on Voice Guard").voteCount(9).build(),
                        PollOption.builder().id("opt-3").text("Keep emergency contacts ready").voteCount(7).build()
                    ))
                    .pollExpiresAt(now.plusDays(7))
                    .category("mental")
                    .hashtags(List.of("safety", "sos"))
                    .likeCount(9)
                    .commentCount(0)
                    .score(35)
                    .createdAt(now.minusHours(5))
                    .build(),

                CommunityPost.builder()
                    .userId(0L)
                    .username("SheCare Team")
                    .anonymous(false)
                    .content("Best comeback to body-shaming comments?\nDrop your funniest or firmest one-liner for when someone randomly comments on your weight, skin, or outfit. Let's build a comeback vault!")
                    .category("mental")
                    .hashtags(List.of("selfcare", "mentalhealth"))
                    .likeCount(21)
                    .commentCount(0)
                    .score(63)
                    .poll(false)
                    .createdAt(now.minusHours(9))
                    .build(),

                CommunityPost.builder()
                    .userId(0L)
                    .username("SheCare Team")
                    .anonymous(false)
                    .content("Quick vibe check — how are you doing today?")
                    .pollQuestion("Quick vibe check — how are you doing today?")
                    .poll(true)
                    .pollOptions(List.of(
                        PollOption.builder().id("opt-0").text("Thriving ✨").voteCount(6).build(),
                        PollOption.builder().id("opt-1").text("Doing okay 💜").voteCount(12).build(),
                        PollOption.builder().id("opt-2").text("Need a nap / reset 😴").voteCount(15).build(),
                        PollOption.builder().id("opt-3").text("Overwhelmed today 🫂").voteCount(8).build()
                    ))
                    .pollExpiresAt(now.plusDays(7))
                    .category("mental")
                    .hashtags(List.of("vibecheck", "mentalhealth"))
                    .likeCount(11)
                    .commentCount(0)
                    .score(30)
                    .createdAt(now.minusDays(1))
                    .build(),

                CommunityPost.builder()
                    .userId(0L)
                    .username("SheCare Team")
                    .anonymous(false)
                    .content("Unpopular opinion: blocking creeps without explaining yourself is self-care.\nYou don't owe anyone a polite reply to disrespect or unwanted DMs. Protect your peace first.")
                    .category("mental")
                    .hashtags(List.of("boundaries", "selfcare"))
                    .likeCount(27)
                    .commentCount(0)
                    .score(81)
                    .poll(false)
                    .createdAt(now.minusDays(1).minusHours(4))
                    .build()
            );

            postRepository.saveAll(starterPosts);
            log.info("Seeded {} starter posts for SheCare Circle.", starterPosts.size());
        } catch (Exception e) {
            log.warn("Could not seed Community starter posts on startup: {}", e.getMessage());
        }
    }
}