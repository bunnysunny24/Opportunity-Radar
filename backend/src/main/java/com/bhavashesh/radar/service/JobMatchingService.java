package com.bhavashesh.radar.service;

import com.bhavashesh.radar.connector.DiscoveredJob;
import com.bhavashesh.radar.model.*;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class JobMatchingService {

    private static final List<String> KNOWN_SKILLS = List.of(
            "Java", "Spring Boot", "Distributed Systems", "Microservices", "SQL", "PostgreSQL",
            "Redis", "Kafka", "RabbitMQ", "Docker", "Kubernetes", "AWS", "Python",
            "TypeScript", "React", "Go", "C++", "AI", "Machine Learning", "LLM", "Data Engineering"
    );

    private static final Pattern INDIA_LOCATION_PATTERN = Pattern.compile(
            "\\b(india|bengaluru|bangalore|hyderabad|chennai|pune|mumbai|gurugram|gurgaon|noida|delhi|new delhi|kolkata|ahmedabad|kochi|trivandrum|thiruvananthapuram|indore|jaipur|coimbatore|mysuru|mysore|chandigarh|bhubaneswar|nagpur|remote\\s*[-,/]?\\s*india)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern SENIOR_OR_EXPERIENCED_PATTERN = Pattern.compile(
            "\\b(senior|sr\\.?|staff|principal|director|manager|vp|vice president|head of|architect|distinguished|fellow|ii|iii|iv|lead\\s+engineer|tech\\s+lead)\\b|\\b([2-9]|1\\d)\\+?\\s*years?\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern INTERN_TITLE_PATTERN = Pattern.compile(
            "\\b(intern|internship|internships|co-op|coop)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern INTERN_OR_2027_PATTERN = Pattern.compile(
            "\\b(intern|internship|internships|co-op|coop|apprentice|apprenticeship|new\\s*grad|university\\s*grad|graduate\\s*(engineer|trainee|software|developer|analyst|program)|campus\\s*(hire|hiring|program)|2027|trainee|fresher|freshers|sde\\s*[-i1]\\b|software\\s+engineer\\s*(i|1)\\b)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern NON_TECH_NOISE_PATTERN = Pattern.compile(
            "\\b(commerce\\s+graduate|mba\\s+finance|chartered\\s+accountant|b\\.com|ca\\s+inter|employment\\s+marketing|internal\\s+auditor|payroll|legal\\s+intern|sales\\s+intern|marketing\\s+intern)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern HR_ROLE_TITLE_PATTERN = Pattern.compile(
            "\\b(hr|human\\s+resources?|talent\\s+acquisition|talent\\s+partner|talent\\s+mobility|recruiter|recruiting|recruitment|people\\s+ops|people\\s+operations|people\\s+partner|people\\s+support|people\\s+experience|hrbp|staffing|employer\\s+branding|campus\\s+recruiting|university\\s+recruiting)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern TECH_ENGINEERING_TITLE_PATTERN = Pattern.compile(
            "\\b(sde|software\\s+(?:engineer|developer|intern)|backend|frontend|full\\s*-?stack|devops|sre|data\\s+(?:engineer|scientist)|machine\\s+learning|cloud\\s+engineer|embedded|firmware|silicon|vlsi|hardware|cyber\\s*security)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final List<String> HR_SKILLS = List.of(
            "Talent Acquisition", "Recruiting", "Recruitment", "People Operations", "People Support",
            "HRBP", "Onboarding", "Sourcing", "Employee Relations", "Workday", "ATS"
    );

    private static final Pattern PAST_BATCH_TITLE_PATTERN = Pattern.compile(
            "\\b(2022|2023|2024|2025|2026)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern PAST_BATCH_DESC_PATTERN = Pattern.compile(
            "\\b((class|batch|cohort|pass\\s*-?outs?|graduating|graduated|graduates?|passout)\\s*(of|in|for|from)?\\s*(2022|2023|2024|2025|2026)|(2022|2023|2024|2025|2026)\\s*(batch|pass\\s*-?outs?|passout|grad|graduate|graduates|graduating|intern|cohort|new\\s*grad)|from\\s+(2022|2023|2024|2025|2026)\\s+batch|fall\\s+2026|summer\\s+2026|winter\\s+2026)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern PURSUING_OR_FINAL_YEAR_PATTERN = Pattern.compile(
            "\\b(currently\\s+pursuing|currently\\s+enrolled|pursuing\\s+(a\\s+)?(bachelor|b\\.?tech|b\\.?e|master|m\\.?tech|degree)|final\\s*-?year|pre-?final\\s*-?year|expected\\s+(to\\s+)?graduat|enrolled\\s+in\\s+(a\\s+)?(full-time\\s+)?(degree|bachelor|university)|undergraduate\\s+student)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern ALREADY_GRADUATED_PATTERN = Pattern.compile(
            "\\b(already\\s+graduated|completed\\s+(their|your)\\s+degree|must\\s+have\\s+graduated|graduated\\s+in\\s+(2022|2023|2024|2025|2026)|national\\s+apprenticeship\\s+training\\s+scheme)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern YEAR_2027_PATTERN = Pattern.compile("\\b2027\\b");
    private static final Pattern LINKEDIN_JOB_ID_PATTERN = Pattern.compile("linkedin\\.com/(?:comm/)?jobs/view/(\\d+)", Pattern.CASE_INSENSITIVE);

    public String extractLinkedInJobId(String url) {
        if (url == null || url.isBlank()) return null;
        var m = LINKEDIN_JOB_ID_PATTERN.matcher(url);
        return m.find() ? m.group(1) : null;
    }

    public String canonicalizeJobUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) return "";
        String liId = extractLinkedInJobId(rawUrl);
        if (liId != null) {
            return "https://www.linkedin.com/jobs/view/" + liId + "/";
        }
        return rawUrl.trim();
    }

    public String normalizeUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) return "";
        String liId = extractLinkedInJobId(rawUrl);
        if (liId != null) {
            return "https://www.linkedin.com/jobs/view/" + liId;
        }
        try {
            URI uri = URI.create(rawUrl.trim());
            String scheme = uri.getScheme() == null ? "https" : uri.getScheme().toLowerCase(Locale.ROOT);
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            String path = uri.getPath() == null ? "" : uri.getPath().replaceAll("/+$", "");
            return scheme + "://" + host + path;
        } catch (Exception e) {
            return rawUrl.trim().split("\\?")[0];
        }
    }

    public String computeDedupKey(String company, String title, String location, String applyUrl) {
        String liId = extractLinkedInJobId(applyUrl);
        String signature;
        if (liId != null) {
            signature = "linkedin-job|" + liId;
        } else {
            String cleanCompany = safeLower(company).replaceAll("[^a-z0-9]+", " ").trim();
            String cleanTitle = safeLower(title)
                    .replaceAll("^job\\s+requisition:\\s*\\d+\\s*", "")
                    .replaceAll("[^a-z0-9]+", " ")
                    .trim();
            String cleanLocation = safeLower(location).replaceAll("[^a-z0-9]+", " ").trim();
            signature = !cleanTitle.isEmpty()
                    ? cleanCompany + "|" + cleanTitle + "|" + cleanLocation
                    : cleanCompany + "|" + normalizeUrl(applyUrl);
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(signature.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            return Integer.toHexString(signature.hashCode());
        }
    }

    public String computeDedupKey(String company, String title, String applyUrl) {
        return computeDedupKey(company, title, "", applyUrl);
    }

    public boolean isIndiaLocation(String location) {
        if (location == null || location.isBlank()) return false;
        return INDIA_LOCATION_PATTERN.matcher(location).find();
    }

    public boolean isHrRoleTitle(String title) {
        if (title == null || title.isBlank()) return false;
        if (SENIOR_OR_EXPERIENCED_PATTERN.matcher(title).find()) return false;
        if (TECH_ENGINEERING_TITLE_PATTERN.matcher(title).find()) return false;
        return HR_ROLE_TITLE_PATTERN.matcher(title).find();
    }

    public boolean isCandidateTitle(String title) {
        if (title == null || title.isBlank()) return false;
        if (SENIOR_OR_EXPERIENCED_PATTERN.matcher(title).find()) return false;
        return INTERN_OR_2027_PATTERN.matcher(title).find() || HR_ROLE_TITLE_PATTERN.matcher(title).find();
    }

    public boolean evaluate2027OrPursuingEligibility(String title, String fullDesc, JobType jobType) {
        String safeTitle = nonNull(title);
        String safeDesc = nonNull(fullDesc);
        String combined = safeTitle + " " + safeDesc;

        if (SENIOR_OR_EXPERIENCED_PATTERN.matcher(safeTitle).find()) {
            return false;
        }
        if (NON_TECH_NOISE_PATTERN.matcher(combined).find()) {
            return false;
        }

        boolean mentions2027 = YEAR_2027_PATTERN.matcher(combined).find();
        boolean mentionsPursuing = PURSUING_OR_FINAL_YEAR_PATTERN.matcher(combined).find();
        boolean mentionsPastBatch = PAST_BATCH_TITLE_PATTERN.matcher(safeTitle).find()
                || PAST_BATCH_DESC_PATTERN.matcher(safeDesc).find();
        boolean alreadyGraduatedOnly = ALREADY_GRADUATED_PATTERN.matcher(combined).find();

        // Reject 2024/2025/2026-only passout or already-graduated roles unless 2027 or pursuing is explicitly stated
        if (mentionsPastBatch && !mentions2027) {
            return false;
        }
        if (alreadyGraduatedOnly && !mentions2027 && !mentionsPursuing) {
            return false;
        }

        if (jobType == JobType.HR) {
            return !SENIOR_OR_EXPERIENCED_PATTERN.matcher(safeDesc).find() || INTERN_TITLE_PATTERN.matcher(safeTitle).find();
        }
        if (jobType == JobType.INTERNSHIP || jobType == JobType.APPRENTICE || jobType == JobType.NEW_GRAD) {
            return true;
        }
        return INTERN_OR_2027_PATTERN.matcher(safeTitle).find() || mentions2027;
    }

    public boolean isInternOr2027Eligible(JobOpportunity job) {
        if (job.getJobType() == JobType.HR) {
            return !SENIOR_OR_EXPERIENCED_PATTERN.matcher(nonNull(job.getTitle())).find();
        }
        if (!job.isBatch2027Eligible()) {
            return false;
        }
        return evaluate2027OrPursuingEligibility(job.getTitle(), job.getDescriptionSnippet(), job.getJobType());
    }

    public void reclassifyJobType(JobOpportunity job) {
        JobType oldType = job.getJobType();
        JobType nextType = detectJobType(nonNull(job.getTitle()).toLowerCase(Locale.ROOT));
        job.setJobType(nextType);
        if (oldType != nextType) {
            if (oldType == JobType.HR && job.getEligibility() != null && job.getEligibility().startsWith("HR ")) {
                job.setEligibility(detectEligibility(nonNull(job.getTitle()) + " " + nonNull(job.getDescriptionSnippet()), null, nextType, null));
            }
            String combined = (nonNull(job.getTitle()) + " " + nonNull(job.getLocation()) + " " + nonNull(job.getDescriptionSnippet())).toLowerCase(Locale.ROOT);
            scoreRelevance(job, combined);
        }
    }

    public boolean passesScopeFilter(JobOpportunity job, RadarSettings settings) {
        if (settings == null) return true;
        if (settings.isIndiaOnly() && !isIndiaLocation(job.getLocation())) {
            return false;
        }
        if (settings.isInternAnd2027Only() && !isInternOr2027Eligible(job)) {
            return false;
        }
        return true;
    }

    public JobOpportunity toOpportunity(DiscoveredJob raw, RadarSettings settings) {
        JobOpportunity job = new JobOpportunity();
        job.setExternalId(truncate(raw.externalId(), 250));
        job.setCompany(truncate(raw.company().trim(), 180));
        job.setTitle(truncate(raw.title().trim(), 580));
        String loc = (raw.location() == null || raw.location().isBlank()) ? "Unspecified" : raw.location().trim();
        job.setLocation(truncate(loc, 950));
        job.setSalary(truncate(raw.salary(), 180));
        job.setDescriptionSnippet(raw.descriptionSnippet());
        job.setSourceType(raw.sourceType());
        job.setSourceName(truncate(raw.sourceName(), 180));
        job.setApplyUrl(truncate(raw.applyUrl().trim(), 1000));
        job.setPostedAt(raw.postedAt());
        job.setDeadline(raw.deadline());
        job.setDiscoveredAt(Instant.now());
        job.setLastSeenAt(Instant.now());
        job.setDedupKey(computeDedupKey(job.getCompany(), job.getTitle(), job.getLocation(), job.getApplyUrl()));

        String fullText = (raw.fullDescription() != null && !raw.fullDescription().isBlank())
                ? raw.fullDescription()
                : nonNull(raw.descriptionSnippet());
        String combined = (job.getTitle() + " " + job.getLocation() + " " + fullText).toLowerCase(Locale.ROOT);

        job.setJobType(detectJobType(job.getTitle().toLowerCase(Locale.ROOT)));
        job.setWorkMode(detectWorkMode(combined));
        job.setSkills(truncate(extractSkills(combined, raw.skills(), job.getJobType()), 580));
        job.setBatch2027Eligible(evaluate2027OrPursuingEligibility(job.getTitle(), fullText, job.getJobType()));
        job.setEligibility(truncate(detectEligibility(job.getTitle() + " " + fullText, raw.eligibility(), job.getJobType(), settings), 380));

        scoreRelevance(job, combined);
        return job;
    }

    private JobType detectJobType(String titleLower) {
        if (!TECH_ENGINEERING_TITLE_PATTERN.matcher(titleLower).find()
                && HR_ROLE_TITLE_PATTERN.matcher(titleLower).find()) {
            return JobType.HR;
        }
        if (INTERN_TITLE_PATTERN.matcher(titleLower).find()) {
            return JobType.INTERNSHIP;
        }
        if (titleLower.contains("apprentice")) {
            return JobType.APPRENTICE;
        }
        if (titleLower.contains("new grad") || titleLower.contains("university grad")
                || titleLower.contains("graduate") || titleLower.contains("trainee")
                || titleLower.contains("campus") || titleLower.contains("2027")) {
            return JobType.NEW_GRAD;
        }
        return JobType.FULL_TIME;
    }

    private WorkMode detectWorkMode(String text) {
        if (text.contains("remote") || text.contains("work from home") || text.contains("wfh")) {
            return WorkMode.REMOTE;
        }
        if (text.contains("hybrid")) {
            return WorkMode.HYBRID;
        }
        if (text.contains("on-site") || text.contains("onsite") || text.contains("in-office")) {
            return WorkMode.ONSITE;
        }
        return WorkMode.UNKNOWN;
    }

    private String extractSkills(String combined, String existingSkills, JobType jobType) {
        List<String> matched = new ArrayList<>();
        if (existingSkills != null && !existingSkills.isBlank()) {
            matched.add(existingSkills.trim());
        }
        List<String> dictionary = jobType == JobType.HR ? HR_SKILLS : KNOWN_SKILLS;
        for (String skill : dictionary) {
            if (combined.contains(skill.toLowerCase(Locale.ROOT)) && !matched.contains(skill)) {
                matched.add(skill);
            }
        }
        return String.join(", ", matched);
    }

    private String detectEligibility(String fullText, String rawEligibility, JobType type, RadarSettings settings) {
        if (rawEligibility != null && !rawEligibility.isBlank()) {
            return rawEligibility;
        }
        String gradYear = String.valueOf(settings != null ? settings.getTargetGraduationYear() : 2027);
        if (YEAR_2027_PATTERN.matcher(fullText).find()) {
            return "Verified in JD: Class of " + gradYear + " eligible";
        }
        if (PURSUING_OR_FINAL_YEAR_PATTERN.matcher(fullText).find()) {
            return "Verified in JD: Currently pursuing / enrolled student";
        }
        return switch (type) {
            case INTERNSHIP -> "Student / Intern — no batch year stated in JD";
            case NEW_GRAD -> "New Grad / Entry-Level — verify " + gradYear + " passout eligibility";
            case APPRENTICE -> "Apprenticeship — verify degree & " + gradYear + " batch eligibility";
            case HR -> INTERN_TITLE_PATTERN.matcher(fullText).find()
                    ? "HR Intern — Student / Entry-level HR role"
                    : "HR / Talent / People Ops role";
            case FULL_TIME -> "Verify experience requirement on official portal";
        };
    }

    private void scoreRelevance(JobOpportunity job, String combined) {
        if (job.getJobType() == JobType.HR) {
            int hrScore = 50;
            List<String> hrReasons = new ArrayList<>();
            hrReasons.add("HR / People Ops");
            if (INTERN_TITLE_PATTERN.matcher(job.getTitle()).find()) {
                hrScore += 20;
                hrReasons.add("HR Intern");
            }
            if (isIndiaLocation(job.getLocation())) {
                hrScore += 15;
                hrReasons.add("India location");
            }
            job.setMatchScore(Math.min(100, hrScore));
            job.setMatchReasons(String.join(" • ", hrReasons));
            // Keep 2027 Best Matches focused on Tech/SDE roles while HR Roles have their own tab
            job.setRelevantForUser(false);
            return;
        }
        int score = 0;
        List<String> reasons = new ArrayList<>();

        if (job.getJobType() == JobType.INTERNSHIP || job.getJobType() == JobType.NEW_GRAD || job.getJobType() == JobType.APPRENTICE) {
            score += 35;
            reasons.add(job.getJobType().name().replace('_', ' '));
        }

        String titleLower = job.getTitle().toLowerCase(Locale.ROOT);
        if (titleLower.contains("backend") || titleLower.contains("java") || titleLower.contains("spring")
                || titleLower.contains("sde") || titleLower.contains("software engineer")
                || titleLower.contains("platform") || titleLower.contains("distributed")) {
            score += 30;
            reasons.add("Core SDE/Backend match");
        } else if (titleLower.contains("ai") || titleLower.contains("ml") || titleLower.contains("data")
                || titleLower.contains("developer") || titleLower.contains("analyst")
                || titleLower.contains("full stack") || titleLower.contains("fullstack")) {
            score += 22;
            reasons.add("2027 Tech role match");
        }

        if (SENIOR_OR_EXPERIENCED_PATTERN.matcher(job.getTitle()).find()) {
            score -= 40;
        }

        if (isIndiaLocation(job.getLocation())) {
            score += 20;
            reasons.add("India location");
        } else if (job.getWorkMode() == WorkMode.REMOTE) {
            score += 10;
        }

        if (combined.contains("java") || combined.contains("spring") || combined.contains("distributed") || combined.contains("microservices")) {
            score += 15;
            reasons.add("Java/Distributed stack");
        }

        int bounded = Math.max(0, Math.min(100, score));
        job.setMatchScore(bounded);
        job.setMatchReasons(reasons.isEmpty() ? "General listing" : String.join(" • ", reasons));
        job.setRelevantForUser(bounded >= 35);
    }

    private String safeLower(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    private String nonNull(String s) {
        return s == null ? "" : s;
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }
}
