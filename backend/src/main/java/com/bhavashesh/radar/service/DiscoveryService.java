package com.bhavashesh.radar.service;

import com.bhavashesh.radar.connector.DiscoveredJob;
import com.bhavashesh.radar.connector.JobSourceConnector;
import com.bhavashesh.radar.model.*;
import com.bhavashesh.radar.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class DiscoveryService {

    private static final Logger log = LoggerFactory.getLogger(DiscoveryService.class);

    private final MonitoredSourceRepository sourceRepo;
    private final JobOpportunityRepository jobRepo;
    private final RadarSettingsRepository settingsRepo;
    private final RefreshRunLogRepository runLogRepo;
    private final List<JobSourceConnector> connectors;
    private final JobMatchingService matchingService;
    private final NotificationService notificationService;
    private final GmailIntegrationService gmailService;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile Instant lastRefreshedAt;
    private volatile Instant nextRefreshAt = Instant.now().plus(Duration.ofMinutes(30));

    public DiscoveryService(
            MonitoredSourceRepository sourceRepo,
            JobOpportunityRepository jobRepo,
            RadarSettingsRepository settingsRepo,
            RefreshRunLogRepository runLogRepo,
            List<JobSourceConnector> connectors,
            JobMatchingService matchingService,
            NotificationService notificationService,
            GmailIntegrationService gmailService) {
        this.sourceRepo = sourceRepo;
        this.jobRepo = jobRepo;
        this.settingsRepo = settingsRepo;
        this.runLogRepo = runLogRepo;
        this.connectors = connectors;
        this.matchingService = matchingService;
        this.notificationService = notificationService;
        this.gmailService = gmailService;
    }

    @Scheduled(fixedRateString = "${radar.scheduler.interval-ms:1800000}", initialDelay = 15000)
    public void scheduledRefresh() {
        runDiscoveryCycle("SCHEDULED_30M", null);
    }

    public RefreshRunLog triggerManualRefresh(String gmailOverridePassword) {
        return runDiscoveryCycle("MANUAL", gmailOverridePassword);
    }

    public RefreshRunLog runDiscoveryCycle(String triggerType, String gmailOverridePassword) {
        if (!running.compareAndSet(false, true)) {
            return runLogRepo.findFirstByOrderByStartedAtDesc().orElseGet(RefreshRunLog::new);
        }

        RefreshRunLog runLog = new RefreshRunLog();
        runLog.setTriggerType(triggerType);
        runLog.setStartedAt(Instant.now());
        runLog = runLogRepo.save(runLog);

        int sourcesChecked = 0;
        int newJobsFound = 0;
        int duplicatesSkipped = 0;
        int emailsParsed = 0;

        try {
            RadarSettings settings = settingsRepo.findById(1L).orElseGet(RadarSettings::new);
            List<MonitoredSource> sources = sourceRepo.findByEnabledTrue();

            for (MonitoredSource source : sources) {
                sourcesChecked++;
                try {
                    JobSourceConnector connector = findConnector(source.getConnectorType());
                    if (connector == null) {
                        source.setLastStatus("SKIPPED");
                        source.setLastError("No connector registered for " + source.getConnectorType());
                        sourceRepo.save(source);
                        continue;
                    }

                    List<DiscoveredJob> fetched = connector.fetchJobs(source);
                    int addedForSource = 0;
                    for (DiscoveredJob raw : fetched) {
                        IngestResult res = ingestJob(raw, settings);
                        if (res == IngestResult.CREATED) {
                            newJobsFound++;
                            addedForSource++;
                        } else if (res == IngestResult.DUPLICATE) {
                            duplicatesSkipped++;
                        }
                    }

                    source.setLastCheckedAt(Instant.now());
                    source.setLastStatus("OK");
                    source.setLastError(null);
                    source.setJobsFoundLastRun(fetched.size());
                    sourceRepo.save(source);
                    log.debug("Source {} checked: {} fetched, {} new", source.getCompanyName(), fetched.size(), addedForSource);
                } catch (Exception ex) {
                    source.setLastCheckedAt(Instant.now());
                    source.setLastStatus("ERROR");
                    source.setLastError(truncate(ex.getMessage(), 450));
                    sourceRepo.save(source);
                    log.warn("Source {} failed: {}", source.getCompanyName(), ex.getMessage());
                }
            }

            if (settings.isGmailImapEnabled()) {
                GmailIntegrationService.GmailSyncResult gmailRes = gmailService.syncRecentEmails(settings, gmailOverridePassword);
                emailsParsed = gmailRes.emailsScanned();
                for (DiscoveredJob raw : gmailRes.discoveredJobs()) {
                    IngestResult res = ingestJob(raw, settings);
                    if (res == IngestResult.CREATED) newJobsFound++;
                    else if (res == IngestResult.DUPLICATE) duplicatesSkipped++;
                }
            }

            runLog.setStatus("COMPLETED");
            runLog.setSummary(String.format("Checked %d sources, found %d new openings, skipped %d existing.",
                    sourcesChecked, newJobsFound, duplicatesSkipped));
        } catch (Exception ex) {
            runLog.setStatus("FAILED");
            runLog.setSummary(truncate(ex.getMessage(), 550));
        } finally {
            Instant now = Instant.now();
            RadarSettings settings = settingsRepo.findById(1L).orElseGet(RadarSettings::new);
            int intervalMinutes = Math.max(5, settings.getRefreshIntervalMinutes());

            lastRefreshedAt = now;
            nextRefreshAt = now.plus(Duration.ofMinutes(intervalMinutes));

            runLog.setFinishedAt(now);
            runLog.setSourcesChecked(sourcesChecked);
            runLog.setNewJobsFound(newJobsFound);
            runLog.setDuplicatesSkipped(duplicatesSkipped);
            runLog.setEmailsParsed(emailsParsed);
            runLog = runLogRepo.save(runLog);

            running.set(false);
            notificationService.broadcastEvent("refresh_completed", Map.of(
                    "newJobsFound", newJobsFound,
                    "sourcesChecked", sourcesChecked,
                    "lastRefreshedAt", lastRefreshedAt.toString(),
                    "nextRefreshAt", nextRefreshAt.toString()
            ));
        }
        return runLog;
    }

    public enum IngestResult { CREATED, DUPLICATE, FILTERED_OUT }

    public IngestResult ingestJob(DiscoveredJob raw, RadarSettings settings) {
        JobOpportunity candidate = matchingService.toOpportunity(raw, settings);
        if (raw.sourceType() != SourceType.MANUAL && !matchingService.passesScopeFilter(candidate, settings)) {
            return IngestResult.FILTERED_OUT;
        }
        var existingOpt = jobRepo.findByDedupKey(candidate.getDedupKey());
        if (existingOpt.isPresent()) {
            JobOpportunity existing = existingOpt.get();
            existing.setLastSeenAt(Instant.now());
            jobRepo.save(existing);
            return IngestResult.DUPLICATE;
        }

        candidate.setNotified(true);
        JobOpportunity saved = jobRepo.save(candidate);
        notificationService.notifyNewJob(saved, settings);
        return IngestResult.CREATED;
    }

    private JobSourceConnector findConnector(SourceType type) {
        return connectors.stream().filter(c -> c.supports(type)).findFirst().orElse(null);
    }

    public Map<String, Object> getRefreshStatus() {
        return Map.of(
                "refreshing", running.get(),
                "lastRefreshedAt", lastRefreshedAt != null ? lastRefreshedAt.toString() : "",
                "nextRefreshAt", nextRefreshAt != null ? nextRefreshAt.toString() : "",
                "recentRuns", runLogRepo.findTop20ByOrderByStartedAtDesc()
        );
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }
}
