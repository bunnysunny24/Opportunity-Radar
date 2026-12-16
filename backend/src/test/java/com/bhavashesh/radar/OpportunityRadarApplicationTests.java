package com.bhavashesh.radar;

import com.bhavashesh.radar.repository.MonitoredSourceRepository;
import com.bhavashesh.radar.repository.RadarSettingsRepository;
import com.bhavashesh.radar.repository.TrackedApplicationRepository;
import com.bhavashesh.radar.service.WebPushService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.test.context.support.DirtiesContextTestExecutionListener;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    private WebPushService webPushService;

    @Test
    void contextLoadsAndSeedsDefaults() {
        assertTrue(settingsRepo.existsById(1L));
        assertTrue(sourceRepo.count() >= 10);
        assertTrue(appRepo.count() >= 5);
        assertFalse(webPushService.getPublicKey().isBlank());
    }
}
