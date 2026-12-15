package com.bhavashesh.radar.config;

import com.bhavashesh.radar.model.*;
import com.bhavashesh.radar.repository.MonitoredSourceRepository;
import com.bhavashesh.radar.repository.RadarSettingsRepository;
import com.bhavashesh.radar.repository.TrackedApplicationRepository;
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

    public DataInitializer(
            RadarSettingsRepository settingsRepo,
            MonitoredSourceRepository sourceRepo,
            TrackedApplicationRepository appRepo) {
        this.settingsRepo = settingsRepo;
        this.sourceRepo = sourceRepo;
        this.appRepo = appRepo;
    }

    @Override
    public void run(String... args) {
        if (!settingsRepo.existsById(1L)) {
            RadarSettings settings = new RadarSettings();
            settings.setId(1L);
            settings.setTargetGraduationYear(2027);
            settings.setRefreshIntervalMinutes(30);
            settings.setFeedMode(FeedMode.ALL_NEWEST_FIRST);
            settings.setIncludeAllTechRoles(true);
            settings.setEmailAlertsEnabled(true);
            settings.setDesktopPushEnabled(true);
            settings.setDailyDigestEnabled(true);
            settingsRepo.save(settings);
        }

        if (sourceRepo.count() == 0) {
            sourceRepo.saveAll(List.of(
                    gh("Stripe", "FINTECH", "stripe"),
                    gh("Rubrik", "TECH", "rubrik"),
                    gh("Cloudflare", "TECH", "cloudflare"),
                    gh("Databricks", "TECH", "databricks"),
                    gh("PhonePe", "FINTECH", "phonepe"),
                    gh("Razorpay", "FINTECH", "razorpay"),
                    gh("Airbnb", "TECH", "airbnb"),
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
