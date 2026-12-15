package com.bhavashesh.radar.service;

import com.bhavashesh.radar.connector.DiscoveredJob;
import com.bhavashesh.radar.model.*;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

@Service
public class JobMatchingService {

    private static final List<String> KNOWN_SKILLS = List.of(
            "Java", "Spring Boot", "Distributed Systems", "Microservices", "SQL", "PostgreSQL",
            "Redis", "Kafka", "RabbitMQ", "Docker", "Kubernetes", "AWS", "Python",
            "TypeScript", "React", "Go", "C++", "AI", "Machine Learning", "LLM", "Data Engineering"
    );

    public String normalizeUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) return "";
        try {
            URI uri = URI.create(rawUrl.trim());
            String scheme = uri.getScheme() == null ? "https" : uri.getScheme().toLowerCase(Locale.ROOT);
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            String path = uri.getPath() == null ? "" : uri.getPath().replaceAll("/+$", "");
            return scheme + "://" + host + path;
        } catch (Exception e) {
            return rawUrl.trim().split("\\?")[0];
        }
    }

    public String computeDedupKey(String company, String title, String applyUrl) {
        String normalized = (safeLower(company) + "|" + safeLower(title).replaceAll("\\s+", " ") + "|" + normalizeUrl(applyUrl));
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(normalized.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            return Integer.toHexString(normalized.hashCode());
        }
    }

    public JobOpportunity toOpportunity(DiscoveredJob raw, RadarSettings settings) {
        JobOpportunity job = new JobOpportunity();
        job.setExternalId(raw.externalId());
        job.setCompany(raw.company().trim());
        job.setTitle(raw.title().trim());
        job.setLocation(raw.location() == null || raw.location().isBlank() ? "Unspecified" : raw.location().trim());
        job.setSalary(raw.salary());
        job.setDescriptionSnippet(raw.descriptionSnippet());
        job.setSourceType(raw.sourceType());
        job.setSourceName(raw.sourceName());
        job.setApplyUrl(raw.applyUrl().trim());
        job.setPostedAt(raw.postedAt());
        job.setDeadline(raw.deadline());
        job.setDiscoveredAt(Instant.now());
        job.setLastSeenAt(Instant.now());
        job.setDedupKey(computeDedupKey(job.getCompany(), job.getTitle(), job.getApplyUrl()));

        String combined = (job.getTitle() + " " + job.getLocation() + " " + nonNull(job.getDescriptionSnippet())).toLowerCase(Locale.ROOT);
        job.setJobType(detectJobType(job.getTitle().toLowerCase(Locale.ROOT)));
        job.setWorkMode(detectWorkMode(combined));
        job.setSkills(extractSkills(combined, raw.skills()));
        job.setEligibility(detectEligibility(combined, raw.eligibility(), job.getJobType(), settings));

        scoreRelevance(job, combined, settings);
        return job;
    }

    private JobType detectJobType(String titleLower) {
        if (titleLower.contains("intern") || titleLower.contains("co-op") || titleLower.contains("coop")) {
            return JobType.INTERNSHIP;
        }
        if (titleLower.contains("apprentice")) {
            return JobType.APPRENTICE;
        }
        if (titleLower.contains("new grad") || titleLower.contains("university grad")
                || titleLower.contains("graduate") || titleLower.contains("trainee")
                || titleLower.contains("campus")) {
            return JobType.NEW_GRAD;
        }
        return JobType.FULL_TIME;
    }

    private WorkMode detectWorkMode(String text) {
        if (text.contains("remote") || text.contains("work from home") || text.contains("wfh")) {
            return WorkMode.REMOTE;
        }
        if (text.contains("hybrid")) {
            return WorkMode.HYBRID;
        }
        if (text.contains("on-site") || text.contains("onsite") || text.contains("in-office")) {
            return WorkMode.ONSITE;
        }
        return WorkMode.UNKNOWN;
    }

    private String extractSkills(String combined, String existingSkills) {
        List<String> matched = new ArrayList<>();
        if (existingSkills != null && !existingSkills.isBlank()) {
            matched.add(existingSkills.trim());
        }
        for (String skill : KNOWN_SKILLS) {
            if (combined.contains(skill.toLowerCase(Locale.ROOT)) && !matched.contains(skill)) {
                matched.add(skill);
            }
        }
        return String.join(", ", matched);
    }

    private String detectEligibility(String combined, String rawEligibility, JobType type, RadarSettings settings) {
        if (rawEligibility != null && !rawEligibility.isBlank()) {
            return rawEligibility;
        }
        String gradYear = String.valueOf(settings != null ? settings.getTargetGraduationYear() : 2027);
        if (combined.contains(gradYear)) {
            return "Class of " + gradYear + " mentioned — verify official listing";
        }
        return switch (type) {
            case INTERNSHIP -> "Student / Internship — verify graduation year (" + gradYear + ")";
            case NEW_GRAD -> "New Grad / Entry-Level — verify " + gradYear + " eligibility";
            case APPRENTICE -> "Apprenticeship — verify degree & batch eligibility";
            case FULL_TIME -> "Verify experience requirement on official portal";
        };
    }

    private void scoreRelevance(JobOpportunity job, String combined, RadarSettings settings) {
        int score = 0;
        List<String> reasons = new ArrayList<>();

        if (job.getJobType() == JobType.INTERNSHIP || job.getJobType() == JobType.NEW_GRAD || job.getJobType() == JobType.APPRENTICE) {
            score += 35;
            reasons.add(job.getJobType().name().replace('_', ' '));
        }

        String titleLower = job.getTitle().toLowerCase(Locale.ROOT);
        if (titleLower.contains("backend") || titleLower.contains("java") || titleLower.contains("spring")
                || titleLower.contains("sde") || titleLower.contains("software engineer")
                || titleLower.contains("platform") || titleLower.contains("distributed")) {
            score += 30;
            reasons.add("Core SDE/Backend match");
        } else if (titleLower.contains("ai") || titleLower.contains("ml") || titleLower.contains("data")
                || titleLower.contains("developer") || titleLower.contains("analyst")
                || titleLower.contains("full stack") || titleLower.contains("fullstack")) {
            score += 22;
            reasons.add("2027 Tech role match");
        }

        // Penalize clearly senior roles so entry-level matches stand out cleanly
        if (titleLower.contains("staff") || titleLower.contains("principal") || titleLower.contains("director")
                || titleLower.contains("vp ") || titleLower.contains("senior") || titleLower.contains("sr.")
                || titleLower.contains("manager") || titleLower.contains("lead ")) {
            score -= 35;
        }

        String locLower = job.getLocation().toLowerCase(Locale.ROOT);
        if (locLower.contains("india") || locLower.contains("bengaluru") || locLower.contains("bangalore")
                || locLower.contains("hyderabad") || locLower.contains("chennai") || locLower.contains("pune")
                || locLower.contains("gurugram") || locLower.contains("noida") || locLower.contains("mumbai")
                || job.getWorkMode() == WorkMode.REMOTE) {
            score += 20;
            reasons.add("India / Remote location");
        } else {
            score += 5;
        }

        if (combined.contains("java") || combined.contains("spring") || combined.contains("distributed") || combined.contains("microservices")) {
            score += 15;
            reasons.add("Java/Distributed stack");
        }

        int bounded = Math.max(0, Math.min(100, score));
        job.setMatchScore(bounded);
        job.setMatchReasons(reasons.isEmpty() ? "General listing" : String.join(" • ", reasons));
        job.setRelevantForUser(bounded >= 35);
    }

    private String safeLower(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    private String nonNull(String s) {
        return s == null ? "" : s;
    }
}
