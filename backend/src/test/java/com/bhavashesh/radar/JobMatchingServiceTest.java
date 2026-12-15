package com.bhavashesh.radar;

import com.bhavashesh.radar.connector.DiscoveredJob;
import com.bhavashesh.radar.model.*;
import com.bhavashesh.radar.service.JobMatchingService;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class JobMatchingServiceTest {

    private final JobMatchingService service = new JobMatchingService();

    @Test
    void deduplicatesUrlsWithDifferentTrackingParams() {
        String key1 = service.computeDedupKey("Stripe", "Software Engineer, New Grad",
                "https://boards.greenhouse.io/stripe/jobs/12345?utm_source=linkedin&gh_src=abc");
        String key2 = service.computeDedupKey("Stripe", "Software Engineer, New Grad",
                "https://boards.greenhouse.io/stripe/jobs/12345/?ref=applynest");
        assertEquals(key1, key2);
    }

    @Test
    void classifiesAndScoresInternshipAndNewGradProperly() {
        RadarSettings settings = new RadarSettings();
        DiscoveredJob intern = new DiscoveredJob(
                "1", "Amazon", "SDE I Intern (Java / Distributed Systems)", "Bengaluru, India",
                null, null, null, "Build scalable Java and Spring Boot services.",
                SourceType.CAREER_PAGE, "Amazon Careers", "https://amazon.jobs/en/jobs/1",
                Instant.now(), null);

        JobOpportunity opp = service.toOpportunity(intern, settings);
        assertEquals(JobType.INTERNSHIP, opp.getJobType());
        assertTrue(opp.isRelevantForUser());
        assertTrue(opp.getMatchScore() >= 70);
        assertTrue(opp.getSkills().contains("Java"));
    }

    @Test
    void penalizesSeniorRoles() {
        RadarSettings settings = new RadarSettings();
        DiscoveredJob senior = new DiscoveredJob(
                "2", "ExampleCorp", "Staff Principal Engineering Manager", "San Francisco, CA",
                null, null, null, "12+ years leading organizations",
                SourceType.GREENHOUSE, "ExampleCorp", "https://boards.greenhouse.io/ex/2",
                Instant.now(), null);

        JobOpportunity opp = service.toOpportunity(senior, settings);
        assertEquals(JobType.FULL_TIME, opp.getJobType());
        assertFalse(opp.isRelevantForUser());
    }
}
