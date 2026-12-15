package com.bhavashesh.radar.config;

import com.bhavashesh.radar.model.*;
import com.bhavashesh.radar.repository.*;
import com.bhavashesh.radar.service.JobMatchingService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Component
public class DataInitializer implements CommandLineRunner {

    private final RadarSettingsRepository settingsRepo;
    private final MonitoredSourceRepository sourceRepo;
    private final TrackedApplicationRepository appRepo;
    private final JobOpportunityRepository jobRepo;
    private final JobMatchingService matchingService;

    public DataInitializer(
            RadarSettingsRepository settingsRepo,
            MonitoredSourceRepository sourceRepo,
            TrackedApplicationRepository appRepo,
            JobOpportunityRepository jobRepo,
            JobMatchingService matchingService) {
        this.settingsRepo = settingsRepo;
        this.sourceRepo = sourceRepo;
        this.appRepo = appRepo;
        this.jobRepo = jobRepo;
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

        // Clean up any pre-existing non-India / non-intern-2027 NEW listings from earlier runs
        if (settings.isIndiaOnly() || settings.isInternAnd2027Only()) {
            List<JobOpportunity> outOfScope = jobRepo.findAll().stream()
                    .filter(j -> j.getStatus() == JobStatus.NEW && j.getSourceType() != SourceType.MANUAL)
                    .filter(j -> !matchingService.passesScopeFilter(j, settings))
                    .toList();
            if (!outOfScope.isEmpty()) {
                jobRepo.deleteAll(outOfScope);
            }
        }

        // Remove known broken 404 Greenhouse board tokens if present from earlier seed
        sourceRepo.findAll().stream()
                .filter(s -> s.getConnectorType() == SourceType.GREENHOUSE
                        && ("phonepe".equalsIgnoreCase(s.getBoardToken()) || "razorpay".equalsIgnoreCase(s.getBoardToken())))
                .forEach(sourceRepo::delete);

        if (sourceRepo.count() == 0) {
            sourceRepo.saveAll(List.of(
                    gh("Stripe", "FINTECH", "stripe"),
                    gh("Rubrik", "TECH", "rubrik"),
                    gh("Cloudflare", "TECH", "cloudflare"),
                    gh("Databricks", "TECH", "databricks"),
                    gh("Airbnb", "TECH", "airbnb"),
                    gh("Postman", "TECH", "postman"),
                    gh("BrowserStack", "TECH", "browserstack"),
                    workday("Target", "ENTERPRISE", "https://target.wd5.myworkdayjobs.com/wday/cxs/target/targetcareers/jobs"),
                    workday("Philips", "ENTERPRISE", "https://philips.wd3.myworkdayjobs.com/wday/cxs/philips/jobs-and-careers/jobs"),
                    workday("HPE", "TECH", "https://hpe.wd5.myworkdayjobs.com/wday/cxs/hpe/Jobsathpe/jobs"),
                    workday("State Street", "FINTECH", "https://statestreet.wd1.myworkdayjobs.com/wday/cxs/statestreet/Global/jobs")
            ));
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
