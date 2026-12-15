package com.bhavashesh.radar.config;

import com.bhavashesh.radar.model.*;
import com.bhavashesh.radar.repository.*;
import com.bhavashesh.radar.service.JobMatchingService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class DataInitializer implements CommandLineRunner {

    private final RadarSettingsRepository settingsRepo;
    private final MonitoredSourceRepository sourceRepo;
    private final TrackedApplicationRepository appRepo;
    private final JobOpportunityRepository jobRepo;
    private final NotificationEventRepository notificationRepo;
    private final JobMatchingService matchingService;

    public DataInitializer(
            RadarSettingsRepository settingsRepo,
            MonitoredSourceRepository sourceRepo,
            TrackedApplicationRepository appRepo,
            JobOpportunityRepository jobRepo,
            NotificationEventRepository notificationRepo,
            JobMatchingService matchingService) {
        this.settingsRepo = settingsRepo;
        this.sourceRepo = sourceRepo;
        this.appRepo = appRepo;
        this.jobRepo = jobRepo;
        this.notificationRepo = notificationRepo;
        this.matchingService = matchingService;
    }

    @Override
    public void run(String... args) {
        RadarSettings settings = settingsRepo.findById(1L).orElseGet(() -> {
            RadarSettings s = new RadarSettings();
            s.setId(1L);
            s.setTargetGraduationYear(2027);
            s.setRefreshIntervalMinutes(30);
            s.setFeedMode(FeedMode.ALL_NEWEST_FIRST);
            s.setIncludeAllTechRoles(true);
            s.setIndiaOnly(true);
            s.setInternAnd2027Only(true);
            s.setEmailAlertsEnabled(true);
            s.setDesktopPushEnabled(true);
            s.setDailyDigestEnabled(true);
            return settingsRepo.save(s);
        });

        // Clean up any pre-existing non-India / non-intern-2027 NEW listings
        if (settings.isIndiaOnly() || settings.isInternAnd2027Only()) {
            List<JobOpportunity> outOfScope = jobRepo.findAll().stream()
                    .filter(j -> j.getStatus() == JobStatus.NEW && j.getSourceType() != SourceType.MANUAL)
                    .filter(j -> !matchingService.passesScopeFilter(j, settings))
                    .toList();
            if (!outOfScope.isEmpty()) {
                jobRepo.deleteAll(outOfScope);
            }
        }

        // Remove orphaned NEW_JOB notifications whose job was purged as out-of-scope
        Set<Long> validJobIds = jobRepo.findAll().stream().map(JobOpportunity::getId).collect(Collectors.toSet());
        List<NotificationEvent> staleNotifs = notificationRepo.findAll().stream()
                .filter(n -> n.getType() == NotificationType.NEW_JOB && n.getJobId() != null && !validJobIds.contains(n.getJobId()))
                .toList();
        if (!staleNotifs.isEmpty()) {
            notificationRepo.deleteAll(staleNotifs);
        }

        // Remove known broken 404 Greenhouse board tokens if present
        Set<String> brokenTokens = Set.of("phonepe", "razorpay", "postman", "browserstack");
        sourceRepo.findAll().stream()
                .filter(s -> s.getConnectorType() == SourceType.GREENHOUSE
                        && s.getBoardToken() != null
                        && brokenTokens.contains(s.getBoardToken().toLowerCase(Locale.ROOT)))
                .forEach(sourceRepo::delete);

        // Idempotently ensure verified live company portals are monitored
        List<MonitoredSource> verifiedSources = List.of(
                // Greenhouse (verified 200 OK)
                gh("Stripe", "FINTECH", "stripe"),
                gh("Rubrik", "TECH", "rubrik"),
                gh("Cloudflare", "TECH", "cloudflare"),
                gh("Databricks", "TECH", "databricks"),
                gh("Airbnb", "TECH", "airbnb"),
                gh("Coinbase", "FINTECH", "coinbase"),
                gh("Twilio", "TECH", "twilio"),
                gh("Okta", "TECH", "okta"),
                gh("MongoDB", "TECH", "mongodb"),
                gh("Elastic", "TECH", "elastic"),
                gh("GitLab", "TECH", "gitlab"),
                gh("Figma", "TECH", "figma"),
                gh("Zscaler", "TECH", "zscaler"),
                gh("Fivetran", "TECH", "fivetran"),
                gh("Datadog", "TECH", "datadog"),
                gh("Dropbox", "TECH", "dropbox"),
                gh("Pinterest", "TECH", "pinterest"),
                gh("Lyft", "TECH", "lyft"),
                gh("Coursera", "TECH", "coursera"),
                // Workday (verified 200 OK with India portals)
                workday("Target", "ENTERPRISE", "https://target.wd5.myworkdayjobs.com/wday/cxs/target/targetcareers/jobs"),
                workday("Philips", "ENTERPRISE", "https://philips.wd3.myworkdayjobs.com/wday/cxs/philips/jobs-and-careers/jobs"),
                workday("HPE", "TECH", "https://hpe.wd5.myworkdayjobs.com/wday/cxs/hpe/Jobsathpe/jobs"),
                workday("HP", "TECH", "https://hp.wd5.myworkdayjobs.com/wday/cxs/hp/ExternalCareerSite/jobs"),
                workday("State Street", "FINTECH", "https://statestreet.wd1.myworkdayjobs.com/wday/cxs/statestreet/Global/jobs"),
                workday("Salesforce", "TECH", "https://salesforce.wd12.myworkdayjobs.com/wday/cxs/salesforce/External_Career_Site/jobs"),
                workday("NVIDIA", "TECH", "https://nvidia.wd5.myworkdayjobs.com/wday/cxs/nvidia/NVIDIAExternalCareerSite/jobs"),
                workday("Adobe", "TECH", "https://adobe.wd5.myworkdayjobs.com/wday/cxs/adobe/external_experienced/jobs"),
                workday("PayPal", "FINTECH", "https://paypal.wd1.myworkdayjobs.com/wday/cxs/paypal/jobs/jobs"),
                workday("Mastercard", "FINTECH", "https://mastercard.wd1.myworkdayjobs.com/wday/cxs/mastercard/CorporateCareers/jobs"),
                workday("Cisco", "TECH", "https://cisco.wd5.myworkdayjobs.com/wday/cxs/cisco/Cisco_Careers/jobs"),
                workday("Thales", "ENTERPRISE", "https://thales.wd3.myworkdayjobs.com/wday/cxs/thales/Careers/jobs"),
                workday("Rolls-Royce", "ENTERPRISE", "https://rollsroyce.wd3.myworkdayjobs.com/wday/cxs/rollsroyce/professional/jobs")
        );

        Set<String> existingNames = sourceRepo.findAll().stream()
                .map(s -> s.getCompanyName().trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());

        List<MonitoredSource> missing = verifiedSources.stream()
                .filter(s -> !existingNames.contains(s.getCompanyName().trim().toLowerCase(Locale.ROOT)))
                .toList();
        if (!missing.isEmpty()) {
            sourceRepo.saveAll(missing);
        }

        if (appRepo.count() == 0) {
            Instant now = Instant.now();
            appRepo.saveAll(List.of(
                    app("Stripe", "Software Engineer, New Grad", "Bengaluru / Global", ApplicationStatus.APPLIED,
                            "Greenhouse / Stripe University Recruiting", "https://stripe.com/jobs/university",
                            now.minus(1, ChronoUnit.HOURS), "We received your Stripe Application"),
                    app("Target", "Apprentice - Technology", "Bengaluru", ApplicationStatus.APPLIED,
                            "Workday", "https://jobs.target.com",
                            now.minus(3, ChronoUnit.HOURS), "Workday application confirmation received"),
                    app("Amazon", "SDE I Intern, Amazon University Talent Acquisition", "Bengaluru", ApplicationStatus.INTERVIEW,
                            "LinkedIn / Amazon University", "https://www.amazon.jobs",
                            now.minus(1, ChronoUnit.DAYS), "University talent acquisition & scheduling history"),
                    app("Thales", "Software Intern", "India", ApplicationStatus.UNDER_CONSIDERATION,
                            "Company Careers", "https://careers.thalesgroup.com",
                            now.minus(2, ChronoUnit.DAYS), "Application under consideration"),
                    app("Bank of America", "Software Engineer", "Gurugram / Mumbai / Hyderabad / Chennai", ApplicationStatus.APPLIED,
                            "ApplyNest / Company Careers", "https://careers.bankofamerica.com",
                            now.minus(2, ChronoUnit.DAYS), "Submitted via portal")
            ));
        }
    }

    private MonitoredSource gh(String company, String category, String token) {
        MonitoredSource s = new MonitoredSource();
        s.setCompanyName(company);
        s.setCategory(category);
        s.setConnectorType(SourceType.GREENHOUSE);
        s.setBoardToken(token);
        s.setEndpointUrl("https://boards-api.greenhouse.io/v1/boards/" + token + "/jobs?content=true");
        s.setEnabled(true);
        return s;
    }

    private MonitoredSource workday(String company, String category, String endpointUrl) {
        MonitoredSource s = new MonitoredSource();
        s.setCompanyName(company);
        s.setCategory(category);
        s.setConnectorType(SourceType.WORKDAY);
        s.setEndpointUrl(endpointUrl);
        s.setEnabled(true);
        return s;
    }

    private TrackedApplication app(
            String company, String role, String location, ApplicationStatus status,
            String source, String url, Instant appliedAt, String note) {
        TrackedApplication a = new TrackedApplication();
        a.setCompany(company);
        a.setRoleTitle(role);
        a.setLocation(location);
        a.setStatus(status);
        a.setSource(source);
        a.setApplyUrl(url);
        a.setAppliedAt(appliedAt);
        a.setLastEmailAt(appliedAt);
        a.setLastUpdateNote(note);
        return a;
    }
}
