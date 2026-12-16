package com.bhavashesh.radar;

import com.bhavashesh.radar.controller.JobController;
import com.bhavashesh.radar.model.*;
import com.bhavashesh.radar.repository.*;
import com.bhavashesh.radar.service.WebPushService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.test.context.support.DirtiesContextTestExecutionListener;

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

    @Test
    void contextLoadsAndSeedsDefaults() {
        assertTrue(settingsRepo.existsById(1L));
        assertTrue(sourceRepo.count() >= 10);
        assertTrue(appRepo.count() >= 5);
        assertFalse(webPushService.getPublicKey().isBlank());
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
}
