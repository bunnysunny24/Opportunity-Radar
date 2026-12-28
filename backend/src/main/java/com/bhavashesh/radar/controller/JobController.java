package com.bhavashesh.radar.controller;

import com.bhavashesh.radar.connector.DiscoveredJob;
import com.bhavashesh.radar.model.*;
import com.bhavashesh.radar.repository.JobOpportunityRepository;
import com.bhavashesh.radar.repository.NotificationEventRepository;
import com.bhavashesh.radar.repository.RadarSettingsRepository;
import com.bhavashesh.radar.repository.TrackedApplicationRepository;
import com.bhavashesh.radar.service.DiscoveryService;
import com.bhavashesh.radar.service.JobMatchingService;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/jobs")
public class JobController {

    private final JobOpportunityRepository jobRepo;
    private final TrackedApplicationRepository appRepo;
    private final NotificationEventRepository notificationRepo;
    private final RadarSettingsRepository settingsRepo;
    private final DiscoveryService discoveryService;
    private final JobMatchingService matchingService;

    public JobController(
            JobOpportunityRepository jobRepo,
            TrackedApplicationRepository appRepo,
            NotificationEventRepository notificationRepo,
            RadarSettingsRepository settingsRepo,
            DiscoveryService discoveryService,
            JobMatchingService matchingService) {
        this.jobRepo = jobRepo;
        this.appRepo = appRepo;
        this.notificationRepo = notificationRepo;
        this.settingsRepo = settingsRepo;
        this.discoveryService = discoveryService;
        this.matchingService = matchingService;
    }

    @GetMapping
    public Map<String, Object> listJobs(
            @RequestParam(required = false) JobType type,
            @RequestParam(required = false) SourceType source,
            @RequestParam(required = false) JobStatus status,
            @RequestParam(required = false, defaultValue = "false") boolean matchedOnly,
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean includeHidden
    ) {
        List<JobOpportunity> all = jobRepo.findAllByOrderByDiscoveredAtDesc();
        RadarSettings settings = settingsRepo.findById(1L).orElseGet(RadarSettings::new);
        String query = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);

        List<JobOpportunity> scoped = all.stream()
                .filter(j -> j.getSourceType() == SourceType.MANUAL || matchingService.passesScopeFilter(j, settings))
                .toList();

        List<JobOpportunity> filtered = scoped.stream()
                .filter(j -> includeHidden || (j.getStatus() != JobStatus.HIDDEN && j.getStatus() != JobStatus.DUPLICATE && j.getStatus() != JobStatus.EXPIRED))
                // Keep HR roles separated inside the HR tab instead of mixing them into the All feed
                .filter(j -> type != null ? j.getJobType() == type : (includeHidden || status == JobStatus.SAVED || j.getJobType() != JobType.HR))
                .filter(j -> source == null || j.getSourceType() == source)
                .filter(j -> status == null || j.getStatus() == status)
                .filter(j -> !matchedOnly || j.isRelevantForUser())
                .filter(j -> query.isEmpty()
                        || j.getTitle().toLowerCase(Locale.ROOT).contains(query)
                        || j.getCompany().toLowerCase(Locale.ROOT).contains(query)
                        || (j.getLocation() != null && j.getLocation().toLowerCase(Locale.ROOT).contains(query))
                        || (j.getSkills() != null && j.getSkills().toLowerCase(Locale.ROOT).contains(query)))
                .toList();

        if (!matchedOnly && settings.getFeedMode() == FeedMode.MATCHED_FIRST) {
            filtered = filtered.stream()
                    .sorted(Comparator.comparingInt(JobOpportunity::getMatchScore).reversed()
                            .thenComparing(JobOpportunity::getDiscoveredAt).reversed())
                    .toList();
        } else if (!matchedOnly && type != JobType.HR && settings.getFeedMode() == FeedMode.MATCHED_ONLY) {
            filtered = filtered.stream().filter(JobOpportunity::isRelevantForUser).toList();
        }

        Instant todayStart = Instant.now().minus(24, ChronoUnit.HOURS);
        long visibleCount = scoped.stream().filter(j -> j.getJobType() != JobType.HR && j.getStatus() != JobStatus.HIDDEN && j.getStatus() != JobStatus.DUPLICATE && j.getStatus() != JobStatus.EXPIRED).count();
        long newToday = scoped.stream().filter(j -> j.getJobType() != JobType.HR && j.getStatus() != JobStatus.HIDDEN && j.getStatus() != JobStatus.DUPLICATE && j.getStatus() != JobStatus.EXPIRED && j.getDiscoveredAt().isAfter(todayStart)).count();
        long internships = scoped.stream().filter(j -> j.getJobType() == JobType.INTERNSHIP && j.getStatus() != JobStatus.HIDDEN && j.getStatus() != JobStatus.DUPLICATE && j.getStatus() != JobStatus.EXPIRED).count();
        long hrRoles = scoped.stream().filter(j -> j.getJobType() == JobType.HR && j.getStatus() != JobStatus.HIDDEN && j.getStatus() != JobStatus.DUPLICATE && j.getStatus() != JobStatus.EXPIRED).count();
        long matchedCount = scoped.stream().filter(j -> j.isRelevantForUser() && j.getStatus() != JobStatus.HIDDEN && j.getStatus() != JobStatus.DUPLICATE && j.getStatus() != JobStatus.EXPIRED).count();

        return Map.of(
                "items", filtered,
                "stats", Map.of(
                        "total", visibleCount,
                        "newToday", newToday,
                        "internships", internships,
                        "hrRoles", hrRoles,
                        "matched", matchedCount
                )
        );
    }

    public record StatusUpdateRequest(JobStatus status) {}

    @PatchMapping("/{id}/status")
    public ResponseEntity<JobOpportunity> updateStatus(@PathVariable Long id, @RequestBody StatusUpdateRequest req) {
        return jobRepo.findById(id).map(job -> {
            job.setStatus(req.status());
            JobOpportunity saved = jobRepo.save(job);

            if (req.status() == JobStatus.APPLIED && appRepo.findByJobOpportunityId(saved.getId()).isEmpty()) {
                TrackedApplication app = new TrackedApplication();
                app.setJobOpportunityId(saved.getId());
                app.setCompany(saved.getCompany());
                app.setRoleTitle(saved.getTitle());
                app.setLocation(saved.getLocation());
                app.setStatus(ApplicationStatus.APPLIED);
                app.setSource(saved.getSourceName());
                app.setApplyUrl(saved.getApplyUrl());
                app.setAppliedAt(Instant.now());
                app.setLastUpdateNote("Marked applied from Job Listings feed");
                appRepo.save(app);
            }
            return ResponseEntity.ok(saved);
        }).orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> deleteJob(@PathVariable Long id) {
        return jobRepo.findById(id).map(job -> {
            // Keep dedupKey as HIDDEN so future 30-min refreshes never re-add or re-alert this unwanted role
            job.setStatus(JobStatus.HIDDEN);
            jobRepo.save(job);
            notificationRepo.deleteByJobId(id);
            return ResponseEntity.noContent().<Void>build();
        }).orElse(ResponseEntity.notFound().build());
    }

    public record ManualJobRequest(
            String company,
            String title,
            String location,
            String applyUrl,
            String description,
            String salary,
            String eligibility
    ) {}

    @PostMapping("/manual")
    public ResponseEntity<Map<String, Object>> addManualJob(@RequestBody ManualJobRequest req) {
        if (req.company() == null || req.company().isBlank() || req.title() == null || req.title().isBlank() || req.applyUrl() == null || req.applyUrl().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "company, title, and applyUrl are required"));
        }
        RadarSettings settings = settingsRepo.findById(1L).orElseGet(RadarSettings::new);
        DiscoveredJob dto = new DiscoveredJob(
                req.applyUrl(),
                req.company(),
                req.title(),
                req.location() == null ? "India / Remote" : req.location(),
                req.salary(),
                req.eligibility(),
                null,
                req.description(),
                SourceType.MANUAL,
                "Manual / LinkedIn Post",
                req.applyUrl(),
                Instant.now(),
                null
        );
        DiscoveryService.IngestResult result = discoveryService.ingestJob(dto, settings);
        return ResponseEntity.ok(Map.of("result", result.name()));
    }
}
