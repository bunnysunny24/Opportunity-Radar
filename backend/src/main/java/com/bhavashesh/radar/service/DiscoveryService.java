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
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.*;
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

    @Scheduled(fixedRateString = "${radar.scheduler.interval-ms:1800000}", initialDelay = 30000)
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
            List<MonitoredSource> sources = sourceRepo.findByEnabledTrue().stream()
                    .sorted(Comparator.comparingInt(this::sourcePriority))
                    .toList();

            record FetchOutcome(MonitoredSource source, List<DiscoveredJob> jobs, String status, String error) {}

            // Bounded 2-thread pool in batches of 10 so heap stays low and user API requests remain responsive
            ExecutorService pool = Executors.newFixedThreadPool(2);
            CompletionService<FetchOutcome> completion = new ExecutorCompletionService<>(pool);
            try {
                int batchSize = 10;
                for (int start = 0; start < sources.size(); start += batchSize) {
                    int end = Math.min(start + batchSize, sources.size());
                    List<MonitoredSource> batch = sources.subList(start, end);
                    for (MonitoredSource source : batch) {
                        completion.submit(() -> {
                            JobSourceConnector connector = findConnector(source.getConnectorType());
                            if (connector == null) {
                                return new FetchOutcome(source, List.of(), "SKIPPED",
                                        "No connector registered for " + source.getConnectorType());
                            }
                            try {
                                List<DiscoveredJob> fetched = connector.fetchJobs(source);
                                return new FetchOutcome(source, fetched, "OK", null);
                            } catch (Exception ex) {
                                return new FetchOutcome(source, List.of(), "ERROR", truncate(ex.getMessage(), 450));
                            }
                        });
                    }

                    for (int i = 0; i < batch.size(); i++) {
                        FetchOutcome outcome = completion.take().get();
                        sourcesChecked++;
                        MonitoredSource source = outcome.source();
                        source.setLastCheckedAt(Instant.now());
                        source.setLastStatus(outcome.status());
                        source.setLastError(outcome.error());

                        if ("OK".equals(outcome.status())) {
                            int addedForSource = 0;
                            for (DiscoveredJob raw : outcome.jobs()) {
                                IngestResult res = ingestJob(raw, settings);
                                if (res == IngestResult.CREATED) {
                                    newJobsFound++;
                                    addedForSource++;
                                } else if (res == IngestResult.DUPLICATE) {
                                    duplicatesSkipped++;
                                }
                            }
                            source.setJobsFoundLastRun(outcome.jobs().size());
                            log.debug("Source {} checked: {} fetched, {} new", source.getCompanyName(), outcome.jobs().size(), addedForSource);
                        } else if ("ERROR".equals(outcome.status())) {
                            log.warn("Source {} failed: {}", source.getCompanyName(), outcome.error());
                        }
                        sourceRepo.save(source);
                    }
                }
            } finally {
                pool.shutdownNow();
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

    private int sourcePriority(MonitoredSource s) {
        if (s.getConnectorType() == SourceType.AMAZON_JOBS || s.getConnectorType() == SourceType.GOOGLE_CAREERS) {
            return 0;
        }
        if (s.getConnectorType() == SourceType.WORKDAY) {
            return 1;
        }
        Set<String> topIndiaTokens = Set.of(
                "stripe", "rubrik", "databricks", "cloudflare", "celonis",
                "inmobi", "jfrog", "netskope", "onetrust", "qualtrics",
                "commvault", "toast", "zscaler", "mongodb", "elastic"
        );
        if (s.getBoardToken() != null && topIndiaTokens.contains(s.getBoardToken().toLowerCase())) {
            return 2;
        }
        return 3;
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
