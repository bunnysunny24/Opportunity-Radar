package com.bhavashesh.radar;

import com.bhavashesh.radar.connector.DiscoveredJob;
import com.bhavashesh.radar.controller.JobController;
import com.bhavashesh.radar.model.*;
import com.bhavashesh.radar.repository.*;
import com.bhavashesh.radar.service.GmailIntegrationService;
import com.bhavashesh.radar.service.JobMatchingService;
import com.bhavashesh.radar.service.WebPushService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.test.context.support.DirtiesContextTestExecutionListener;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:radartest;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "radar.scheduler.enabled=false"
})
@TestExecutionListeners(
        listeners = {DependencyInjectionTestExecutionListener.class, DirtiesContextTestExecutionListener.class}
)
class OpportunityRadarApplicationTests {

    @Autowired
    private RadarSettingsRepository settingsRepo;

    @Autowired
    private MonitoredSourceRepository sourceRepo;

    @Autowired
    private TrackedApplicationRepository appRepo;

    @Autowired
    private JobOpportunityRepository jobRepo;

    @Autowired
    private NotificationEventRepository notificationRepo;

    @Autowired
    private JobController jobController;

    @Autowired
    private WebPushService webPushService;

    @Autowired
    private GmailIntegrationService gmailService;

    @Autowired
    private JobMatchingService matchingService;

    @Test
    void contextLoadsAndSeedsDefaults() {
        assertTrue(settingsRepo.existsById(1L));
        assertTrue(sourceRepo.count() >= 10);
        assertTrue(appRepo.count() >= 5);
        assertFalse(webPushService.getPublicKey().isBlank());
    }

    @Test
    void parsesLinkedInAlertEmailWithTrueCompanyAndDeduplicatesLinks() {
        String html = """
                <html><body>
                <a href="https://www.linkedin.com/comm/jobs/view/4503061807/?trk=intro">Hi Bhavashesh, Citi is hiring for a Software Engineer role. This is based on your alert for intern.</a>
                <a href="https://www.linkedin.com/comm/jobs/view/4503061807/?trk=jobcard_body">Software Engineer, New Grad (Remote)</a>
                <a href="https://www.linkedin.com/comm/jobs/view/4503061807/?trk=job_posting">Software Engineer, New Grad (Remote) Crewlia &middot; India (Remote) Easy Apply</a>
                <a href="https://www.linkedin.com/comm/jobs/view/4487346252/?trk=job_card">Software Engineer 1 (Java Developer) Sophos &middot; India (Remote)</a>
                </body></html>
                """;
        List<DiscoveredJob> jobs = gmailService.parseJobsFromAlertHtml(
                "jobalerts-noreply@linkedin.com",
                "Java Developer at Citi",
                html,
                Instant.now());
        assertEquals(2, jobs.size());

        DiscoveredJob first = jobs.get(0);
        assertEquals("Crewlia", first.company());
        assertEquals("Software Engineer, New Grad (Remote)", first.title());
        assertEquals("India (Remote)", first.location());
        assertEquals("https://www.linkedin.com/jobs/view/4503061807/", first.applyUrl());

        DiscoveredJob second = jobs.get(1);
        assertEquals("Sophos", second.company());
        assertEquals("Software Engineer 1 (Java Developer)", second.title());
        assertEquals("India (Remote)", second.location());

        assertEquals(
                matchingService.computeDedupKey("Citi", "A", "India", "https://www.linkedin.com/comm/jobs/view/4503061807/?otpToken=abc"),
                matchingService.computeDedupKey("Crewlia", "B", "India", "https://www.linkedin.com/jobs/view/4503061807/")
        );
    }

    @Test
    void deleteJobHidesListingAndRemovesNotifications() {
        JobOpportunity job = new JobOpportunity();
        job.setDedupKey("test-delete-key-123");
        job.setCompany("TestCorp");
        job.setTitle("Unwanted Intern Role");
        job.setLocation("Bengaluru, India");
        job.setSourceType(SourceType.GREENHOUSE);
        job.setSourceName("TestCorp (Greenhouse)");
        job.setApplyUrl("https://example.com/jobs/1");
        job = jobRepo.save(job);

        NotificationEvent notif = new NotificationEvent();
        notif.setType(NotificationType.NEW_JOB);
        notif.setTitle("TestCorp — Unwanted Intern Role");
        notif.setJobId(job.getId());
        notif = notificationRepo.save(notif);

        ResponseEntity<Void> res = jobController.deleteJob(job.getId());
        assertEquals(HttpStatus.NO_CONTENT, res.getStatusCode());

        JobOpportunity updated = jobRepo.findById(job.getId()).orElseThrow();
        assertEquals(JobStatus.HIDDEN, updated.getStatus());
        assertFalse(notificationRepo.existsById(notif.getId()));

        ResponseEntity<Void> missing = jobController.deleteJob(9999999L);
        assertEquals(HttpStatus.NOT_FOUND, missing.getStatusCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void separatesHrRolesFromAllTab() {
        RadarSettings settings = settingsRepo.findById(1L).orElseThrow();
        JobOpportunity techJob = matchingService.toOpportunity(new DiscoveredJob(
                "tech-hr-test-1", "Stripe", "Software Engineer Intern", "Bengaluru, India",
                null, null, null, "Currently pursuing B.Tech.",
                SourceType.GREENHOUSE, "Stripe (Greenhouse)", "https://example.com/tech",
                Instant.now(), null), settings);
        JobOpportunity hrJob = matchingService.toOpportunity(new DiscoveredJob(
                "tech-hr-test-2", "Stripe", "People Support Associate", "Bengaluru, India",
                null, null, null, "Coordinate recruiting interviews.",
                SourceType.GREENHOUSE, "Stripe (Greenhouse)", "https://example.com/hr",
                Instant.now(), null), settings);
        jobRepo.saveAll(List.of(techJob, hrJob));

        var allRes = jobController.listJobs(null, null, null, false, null, false);
        List<JobOpportunity> allItems = (List<JobOpportunity>) allRes.get("items");
        assertTrue(allItems.stream().anyMatch(j -> "Software Engineer Intern".equals(j.getTitle())));
        assertFalse(allItems.stream().anyMatch(j -> j.getJobType() == JobType.HR));

        var hrRes = jobController.listJobs(JobType.HR, null, null, false, null, false);
        List<JobOpportunity> hrItems = (List<JobOpportunity>) hrRes.get("items");
        assertEquals(1, hrItems.size());
        assertEquals("People Support Associate", hrItems.get(0).getTitle());
    }
}
