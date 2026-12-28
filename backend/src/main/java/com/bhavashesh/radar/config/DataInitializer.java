package com.bhavashesh.radar.config;

import com.bhavashesh.radar.model.*;
import com.bhavashesh.radar.repository.*;
import com.bhavashesh.radar.service.GmailIntegrationService;
import com.bhavashesh.radar.service.JobMatchingService;
import org.jsoup.Jsoup;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
    private final JdbcTemplate jdbcTemplate;

    public DataInitializer(
            RadarSettingsRepository settingsRepo,
            MonitoredSourceRepository sourceRepo,
            TrackedApplicationRepository appRepo,
            JobOpportunityRepository jobRepo,
            NotificationEventRepository notificationRepo,
            JobMatchingService matchingService,
            JdbcTemplate jdbcTemplate) {
        this.settingsRepo = settingsRepo;
        this.sourceRepo = sourceRepo;
        this.appRepo = appRepo;
        this.jobRepo = jobRepo;
        this.notificationRepo = notificationRepo;
        this.matchingService = matchingService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(String... args) {
        widenSourceTypeColumns();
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

        repairEmailAlertJobs();

        // Reclassify jobType and purge unverified legacy or out-of-scope NEW listings so full-JD 2027 verification runs cleanly
        if (settings.isIndiaOnly() || settings.isInternAnd2027Only()) {
            List<JobOpportunity> allNew = jobRepo.findAll().stream()
                    .filter(j -> j.getStatus() == JobStatus.NEW
                            && j.getSourceType() != SourceType.MANUAL
                            && j.getSourceType() != SourceType.LINKEDIN_ALERT
                            && j.getSourceType() != SourceType.GMAIL_DIGEST)
                    .toList();
            allNew.forEach(matchingService::reclassifyJobType);
            List<JobOpportunity> toDelete = allNew.stream()
                    .filter(j -> !matchingService.passesScopeFilter(j, settings)
                            || (j.getJobType() != JobType.HR && j.getEligibility() != null && !j.getEligibility().startsWith("Verified in JD:") && !j.getEligibility().contains("no batch year stated")))
                    .toList();
            if (!toDelete.isEmpty()) {
                jobRepo.deleteAll(toDelete);
                jobRepo.flush();
            }
            List<JobOpportunity> toSaveReclassified = allNew.stream()
                    .filter(j -> !toDelete.contains(j))
                    .toList();
            if (!toSaveReclassified.isEmpty()) {
                toSaveReclassified.forEach(j -> {
                    if (j.getDescriptionSnippet() != null && j.getDescriptionSnippet().contains("<")) {
                        String clean = Jsoup.parse(j.getDescriptionSnippet()).text();
                        j.setDescriptionSnippet(clean.length() > 480 ? clean.substring(0, 477) + "..." : clean);
                    }
                });
                jobRepo.saveAll(toSaveReclassified);
            }

            // Recompute dedupKey by company + title + location (or LinkedIn job ID) and remove any existing duplicate requisitions
            List<JobOpportunity> remaining = jobRepo.findAllByOrderByDiscoveredAtDesc();
            Set<String> seenKeys = new java.util.HashSet<>();
            List<JobOpportunity> duplicates = new java.util.ArrayList<>();
            List<JobOpportunity> updatedKeys = new java.util.ArrayList<>();
            for (JobOpportunity j : remaining) {
                String newKey = matchingService.computeDedupKey(j.getCompany(), j.getTitle(), j.getLocation(), j.getApplyUrl());
                if (!seenKeys.add(newKey)) {
                    duplicates.add(j);
                } else if (!newKey.equals(j.getDedupKey())) {
                    j.setDedupKey(newKey);
                    updatedKeys.add(j);
                }
            }
            if (!duplicates.isEmpty()) {
                jobRepo.deleteAll(duplicates);
                jobRepo.flush();
            }
            if (!updatedKeys.isEmpty()) {
                jobRepo.saveAll(updatedKeys);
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
                gh("Celonis", "TECH", "celonis"),
                gh("Toast", "FINTECH", "toast"),
                gh("Samsara", "TECH", "samsara"),
                gh("Brex", "FINTECH", "brex"),
                gh("Affirm", "FINTECH", "affirm"),
                gh("Robinhood", "FINTECH", "robinhood"),
                gh("Reddit", "TECH", "reddit"),
                gh("Scale AI", "TECH", "scaleai"),
                gh("Klaviyo", "TECH", "klaviyo"),
                gh("Asana", "TECH", "asana"),
                gh("Instacart", "TECH", "instacart"),
                gh("Gusto", "FINTECH", "gusto"),
                gh("Vercel", "TECH", "vercel"),
                gh("Anthropic", "TECH", "anthropic"),
                gh("Waymo", "TECH", "waymo"),
                gh("Algolia", "TECH", "algolia"),
                gh("Appian", "TECH", "appian"),
                gh("AppLovin", "TECH", "applovin"),
                gh("Astranis", "ENTERPRISE", "astranis"),
                gh("Betterment", "FINTECH", "betterment"),
                gh("Blend", "FINTECH", "blend"),
                gh("Block", "FINTECH", "block"),
                gh("Branch", "TECH", "branch"),
                gh("Braze", "TECH", "braze"),
                gh("Buildkite", "TECH", "buildkite"),
                gh("Canonical", "TECH", "canonical"),
                gh("Carta", "FINTECH", "carta"),
                gh("Calendly", "TECH", "calendly"),
                gh("Checkr", "TECH", "checkr"),
                gh("CircleCI", "TECH", "circleci"),
                gh("Cockroach Labs", "TECH", "cockroachlabs"),
                gh("Collibra", "TECH", "collibra"),
                gh("Commvault", "TECH", "commvault"),
                gh("Contentful", "TECH", "contentful"),
                gh("CoreWeave", "TECH", "coreweave"),
                gh("Deliveroo", "TECH", "deliveroo"),
                gh("Descript", "TECH", "descript"),
                gh("EarnIn", "FINTECH", "earnin"),
                gh("Fastly", "TECH", "fastly"),
                gh("Fireblocks", "FINTECH", "fireblocks"),
                gh("Flexport", "TECH", "flexport"),
                gh("Forter", "FINTECH", "forter"),
                gh("Gemini", "FINTECH", "gemini"),
                gh("GoCardless", "FINTECH", "gocardless"),
                gh("GoDaddy", "TECH", "godaddy"),
                gh("Graphcore", "TECH", "graphcore"),
                gh("Greenhouse", "TECH", "greenhouse"),
                gh("HelloFresh", "TECH", "hellofresh"),
                gh("Honeycomb", "TECH", "honeycomb"),
                gh("Human Interest", "FINTECH", "humaninterest"),
                gh("Huntress", "TECH", "huntress"),
                gh("ID.me", "TECH", "idme"),
                gh("InMobi", "TECH", "inmobi"),
                gh("Intercom", "TECH", "intercom"),
                gh("JFrog", "TECH", "jfrog"),
                gh("Justworks", "FINTECH", "justworks"),
                gh("Khan Academy", "TECH", "khanacademy"),
                gh("LaunchDarkly", "TECH", "launchdarkly"),
                gh("Lattice", "TECH", "lattice"),
                gh("Lob", "TECH", "lob"),
                gh("Make", "TECH", "make"),
                gh("Mattermost", "TECH", "mattermost"),
                gh("Mercury", "FINTECH", "mercury"),
                gh("Mixpanel", "TECH", "mixpanel"),
                gh("Monzo", "FINTECH", "monzo"),
                gh("N26", "FINTECH", "n26"),
                gh("Nasdaq", "FINTECH", "nasdaq"),
                gh("Netlify", "TECH", "netlify"),
                gh("Netskope", "TECH", "netskope"),
                gh("Neuralink", "TECH", "neuralink"),
                gh("New Relic", "TECH", "newrelic"),
                gh("Nextdoor", "TECH", "nextdoor"),
                gh("Nuro", "TECH", "nuro"),
                gh("OfferUp", "TECH", "offerup"),
                gh("OneTrust", "TECH", "onetrust"),
                gh("PagerDuty", "TECH", "pagerduty"),
                gh("Payoneer", "FINTECH", "payoneer"),
                gh("Peloton", "TECH", "peloton"),
                gh("Pendo", "TECH", "pendo"),
                gh("Qualtrics", "TECH", "qualtrics"),
                gh("Ripple", "FINTECH", "ripple"),
                gh("Roblox", "TECH", "roblox"),
                gh("SeatGeek", "TECH", "seatgeek"),
                gh("Sendbird", "TECH", "sendbird"),
                gh("Similarweb", "TECH", "similarweb"),
                gh("SingleStore", "TECH", "singlestore"),
                gh("Smartsheet", "TECH", "smartsheet"),
                gh("SoFi", "FINTECH", "sofi"),
                gh("Squarespace", "TECH", "squarespace"),
                gh("StackBlitz", "TECH", "stackblitz"),
                gh("Starburst", "TECH", "starburst"),
                gh("Synack", "TECH", "synack"),
                gh("Taboola", "TECH", "taboola"),
                gh("Tailscale", "TECH", "tailscale"),
                gh("Tanium", "TECH", "tanium"),
                gh("Tigera", "TECH", "tigera"),
                gh("Navan (TripActions)", "TECH", "tripactions"),
                gh("Turing", "TECH", "turing"),
                gh("Twitch", "TECH", "twitch"),
                gh("Upstart", "FINTECH", "upstart"),
                gh("Upwork", "TECH", "upwork"),
                gh("Verkada", "TECH", "verkada"),
                gh("Workato", "TECH", "workato"),
                gh("Yext", "TECH", "yext"),
                gh("Yugabyte", "TECH", "yugabyte"),
                gh("Zocdoc", "TECH", "zocdoc"),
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
                workday("Rolls-Royce", "ENTERPRISE", "https://rollsroyce.wd3.myworkdayjobs.com/wday/cxs/rollsroyce/professional/jobs"),
                workday("Citi", "FINTECH", "https://citi.wd5.myworkdayjobs.com/wday/cxs/citi/2/jobs"),
                workday("Deutsche Bank", "FINTECH", "https://db.wd3.myworkdayjobs.com/wday/cxs/db/DBWebsite/jobs"),
                workday("Morgan Stanley", "FINTECH", "https://ms.wd5.myworkdayjobs.com/wday/cxs/ms/External/jobs"),
                workday("BlackRock", "FINTECH", "https://blackrock.wd1.myworkdayjobs.com/wday/cxs/blackrock/BlackRock_Professional/jobs"),
                workday("Fidelity", "FINTECH", "https://fmr.wd1.myworkdayjobs.com/wday/cxs/fmr/FidelityCareers/jobs"),
                workday("Intel", "TECH", "https://intel.wd1.myworkdayjobs.com/wday/cxs/intel/External/jobs"),
                workday("Cadence", "TECH", "https://cadence.wd1.myworkdayjobs.com/wday/cxs/cadence/External_Careers/jobs"),
                workday("Micron", "TECH", "https://micron.wd1.myworkdayjobs.com/wday/cxs/micron/External/jobs"),
                workday("Broadcom", "TECH", "https://broadcom.wd1.myworkdayjobs.com/wday/cxs/broadcom/External_Career/jobs"),
                workday("eBay", "TECH", "https://ebay.wd5.myworkdayjobs.com/wday/cxs/ebay/apply/jobs"),
                workday("Workday", "TECH", "https://workday.wd5.myworkdayjobs.com/wday/cxs/workday/Workday/jobs"),
                workday("Autodesk", "TECH", "https://autodesk.wd1.myworkdayjobs.com/wday/cxs/autodesk/Ext/jobs"),
                workday("Boeing", "ENTERPRISE", "https://boeing.wd1.myworkdayjobs.com/wday/cxs/boeing/EXTERNAL_CAREERS/jobs"),
                workday("Applied Materials", "TECH", "https://amat.wd1.myworkdayjobs.com/wday/cxs/amat/External/jobs"),
                workday("KLA", "TECH", "https://kla.wd1.myworkdayjobs.com/wday/cxs/kla/Search/jobs"),
                workday("Airbus", "ENTERPRISE", "https://ag.wd3.myworkdayjobs.com/wday/cxs/ag/Airbus/jobs"),
                workday("CrowdStrike", "TECH", "https://crowdstrike.wd5.myworkdayjobs.com/wday/cxs/crowdstrike/crowdstrikecareers/jobs"),
                workday("Red Hat", "TECH", "https://redhat.wd5.myworkdayjobs.com/wday/cxs/redhat/jobs/jobs"),
                workday("Wells Fargo", "FINTECH", "https://wf.wd1.myworkdayjobs.com/wday/cxs/wf/WellsFargoJobs/jobs"),
                workday("F5", "TECH", "https://ffive.wd5.myworkdayjobs.com/wday/cxs/ffive/f5jobs/jobs"),
                workday("Thomson Reuters", "TECH", "https://thomsonreuters.wd5.myworkdayjobs.com/wday/cxs/thomsonreuters/External_Career_Site/jobs"),
                workday("S&P Global", "FINTECH", "https://spgi.wd5.myworkdayjobs.com/wday/cxs/spgi/SPGI_Careers/jobs"),
                workday("Warner Bros Discovery", "ENTERPRISE", "https://warnerbros.wd5.myworkdayjobs.com/wday/cxs/warnerbros/global/jobs"),
                workday("Barclays", "FINTECH", "https://barclays.wd3.myworkdayjobs.com/wday/cxs/barclays/External_Career_Site_Barclays/jobs"),
                workday("Nike", "ENTERPRISE", "https://nike.wd1.myworkdayjobs.com/wday/cxs/nike/nke/jobs"),
                workday("Motorola Solutions", "TECH", "https://motorolasolutions.wd5.myworkdayjobs.com/wday/cxs/motorolasolutions/Careers/jobs"),
                workday("Sony", "TECH", "https://sonyglobal.wd1.myworkdayjobs.com/wday/cxs/sonyglobal/SonyGlobalCareers/jobs"),
                workday("Zoom", "TECH", "https://zoom.wd5.myworkdayjobs.com/wday/cxs/zoom/Zoom/jobs"),
                workday("Yahoo", "TECH", "https://ouryahoo.wd5.myworkdayjobs.com/wday/cxs/ouryahoo/careers/jobs"),
                workday("PwC", "ENTERPRISE", "https://pwc.wd3.myworkdayjobs.com/wday/cxs/pwc/Global_Experienced_Careers/jobs"),
                workday("AT&T", "ENTERPRISE", "https://att.wd1.myworkdayjobs.com/wday/cxs/att/ATTGeneral/jobs"),
                workday("Global Payments", "FINTECH", "https://tsys.wd1.myworkdayjobs.com/wday/cxs/tsys/TSYS/jobs"),
                workday("Bank of America", "FINTECH", "https://ghr.wd1.myworkdayjobs.com/wday/cxs/ghr/Lateral-US/jobs"),
                // Direct Company Career Portals
                directPortal("Amazon", "TECH", SourceType.AMAZON_JOBS, "https://www.amazon.jobs/en/search.json?offset=0&result_limit=25&sort=recent&country=IND&category_type=studentprograms"),
                directPortal("Google", "TECH", SourceType.GOOGLE_CAREERS, "https://www.google.com/about/careers/applications/jobs/results/?location=India&target_level=INTERN_AND_APPRENTICE")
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
        s.setEndpointUrl("https://boards-api.greenhouse.io/v1/boards/" + token + "/jobs");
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

    private MonitoredSource directPortal(String company, String category, SourceType type, String endpointUrl) {
        MonitoredSource s = new MonitoredSource();
        s.setCompanyName(company);
        s.setCategory(category);
        s.setConnectorType(type);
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

    private void repairEmailAlertJobs() {
        List<JobOpportunity> emailJobs = jobRepo.findAllByOrderByDiscoveredAtDesc().stream()
                .filter(j -> j.getSourceType() == SourceType.LINKEDIN_ALERT || j.getSourceType() == SourceType.GMAIL_DIGEST)
                .toList();
        if (emailJobs.isEmpty()) {
            return;
        }

        List<JobOpportunity> toDelete = new java.util.ArrayList<>();
        Map<String, List<JobOpportunity>> byLinkedInId = new java.util.LinkedHashMap<>();
        List<JobOpportunity> nonLinkedIn = new java.util.ArrayList<>();

        for (JobOpportunity job : emailJobs) {
            String titleLower = job.getTitle() == null ? "" : job.getTitle().toLowerCase(Locale.ROOT).trim();
            String urlLower = job.getApplyUrl() == null ? "" : job.getApplyUrl().toLowerCase(Locale.ROOT);
            boolean isIntroOrConfirmation = titleLower.startsWith("hi ")
                    || titleLower.contains("this is based on your alert")
                    || titleLower.contains("is hiring for a ")
                    || urlLower.contains("email_application_confirmation");
            if (isIntroOrConfirmation && job.getStatus() == JobStatus.NEW) {
                toDelete.add(job);
                continue;
            }
            String liId = matchingService.extractLinkedInJobId(job.getApplyUrl());
            if (liId != null) {
                byLinkedInId.computeIfAbsent(liId, k -> new java.util.ArrayList<>()).add(job);
            } else {
                nonLinkedIn.add(job);
            }
        }

        List<JobOpportunity> toSave = new java.util.ArrayList<>();

        for (List<JobOpportunity> group : byLinkedInId.values()) {
            // Prefer keeping any non-NEW row (HIDDEN/APPLIED/SAVED) first, then cleanest card
            group.sort((a, b) -> {
                int pa = a.getStatus() == JobStatus.NEW ? 1 : 0;
                int pb = b.getStatus() == JobStatus.NEW ? 1 : 0;
                if (pa != pb) return Integer.compare(pa, pb);
                return Long.compare(b.getId(), a.getId());
            });
            JobOpportunity keeper = group.get(0);
            String shortTitle = null;
            String fullCardText = keeper.getTitle();
            for (JobOpportunity item : group) {
                String t = item.getTitle() == null ? "" : item.getTitle().trim();
                if (t.contains("·") || t.contains("•")) {
                    if (fullCardText == null || t.length() >= fullCardText.length()) {
                        fullCardText = t;
                    }
                } else if (!t.isEmpty() && (shortTitle == null || t.length() < shortTitle.length())) {
                    shortTitle = t;
                }
            }
            GmailIntegrationService.ParsedCard parsed = GmailIntegrationService.parseLinkedInOrDigestText(
                    shortTitle, fullCardText, keeper.getCompany(), keeper.getLocation(), null);

            if (parsed.title() != null && !parsed.title().isBlank()) {
                keeper.setTitle(parsed.title().length() > 580 ? parsed.title().substring(0, 580) : parsed.title());
            }
            if (parsed.company() != null && !parsed.company().isBlank()) {
                keeper.setCompany(parsed.company().length() > 180 ? parsed.company().substring(0, 180) : parsed.company());
            }
            if (parsed.location() != null && !parsed.location().isBlank()) {
                keeper.setLocation(parsed.location().length() > 950 ? parsed.location().substring(0, 950) : parsed.location());
            }
            keeper.setApplyUrl(matchingService.canonicalizeJobUrl(keeper.getApplyUrl()));
            keeper.setDescriptionSnippet("LinkedIn Job Alert — " + keeper.getCompany() + " · " + keeper.getLocation());
            keeper.setEligibility("Verify in email / portal");
            keeper.setDedupKey(matchingService.computeDedupKey(keeper.getCompany(), keeper.getTitle(), keeper.getLocation(), keeper.getApplyUrl()));
            matchingService.reclassifyJobType(keeper);
            toSave.add(keeper);

            for (int i = 1; i < group.size(); i++) {
                toDelete.add(group.get(i));
            }
        }

        for (JobOpportunity job : nonLinkedIn) {
            GmailIntegrationService.ParsedCard parsed = GmailIntegrationService.parseLinkedInOrDigestText(
                    job.getTitle(), job.getTitle(), job.getCompany(), job.getLocation(), null);
            boolean changed = false;
            if (parsed.title() != null && !parsed.title().isBlank() && !parsed.title().equals(job.getTitle())) {
                job.setTitle(parsed.title());
                changed = true;
            }
            if (parsed.company() != null && !parsed.company().isBlank() && !parsed.company().equals(job.getCompany())) {
                job.setCompany(parsed.company());
                job.setDescriptionSnippet("Gmail Job Alert — " + parsed.company());
                changed = true;
            }
            if (changed) {
                job.setDedupKey(matchingService.computeDedupKey(job.getCompany(), job.getTitle(), job.getLocation(), job.getApplyUrl()));
                toSave.add(job);
            }
        }

        if (!toDelete.isEmpty()) {
            jobRepo.deleteAll(toDelete);
            jobRepo.flush();
        }
        if (!toSave.isEmpty()) {
            jobRepo.saveAll(toSave);
            jobRepo.flush();
        }
    }

    private void widenSourceTypeColumns() {
        List<String> ddlStatements = List.of(
                "ALTER TABLE monitored_sources ALTER COLUMN connector_type VARCHAR(32)",
                "ALTER TABLE job_opportunities ALTER COLUMN source_type VARCHAR(32)",
                "ALTER TABLE job_opportunities ALTER COLUMN job_type VARCHAR(32)",
                "ALTER TABLE monitored_sources DROP CONSTRAINT IF EXISTS monitored_sources_connector_type_check",
                "ALTER TABLE job_opportunities DROP CONSTRAINT IF EXISTS job_opportunities_source_type_check",
                "ALTER TABLE job_opportunities DROP CONSTRAINT IF EXISTS job_opportunities_job_type_check"
        );
        for (String sql : ddlStatements) {
            try {
                jdbcTemplate.execute(sql);
            } catch (Exception ignored) {
            }
        }
    }
}
