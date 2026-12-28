package com.bhavashesh.radar.service;

import com.bhavashesh.radar.connector.DiscoveredJob;
import com.bhavashesh.radar.model.*;
import com.bhavashesh.radar.repository.TrackedApplicationRepository;
import jakarta.mail.*;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.search.ComparisonTerm;
import jakarta.mail.search.ReceivedDateTerm;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class GmailIntegrationService {

    private static final Logger log = LoggerFactory.getLogger(GmailIntegrationService.class);
    private static final Pattern OTP_DIGITS = Pattern.compile("\\b\\d{4,8}\\b");
    private static final Pattern BADGE_TAIL_PATTERN = Pattern.compile(
            "\\s*(?:Easy Apply|Actively recruiting|Be an early applicant|Promoted(?:\\s+by\\s+hirer)?|\\d+\\+?\\s+connections?|\\d+\\s+school\\s+alumn?\\w*|\\d+\\s+company\\s+alumn?\\w*).*$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern TITLE_ROLE_SPLIT_PATTERN = Pattern.compile(
            "^(.+?(?:\\([^)]+\\)|\\b(?:Internship|Intern|Developer|Engineer|Apprentice|Trainee|Analyst|Associate|Architect|Scientist|Manager|Consultant|Grad|Graduate|SDE\\s*[I1]?|Cloud|Technology)))\\s+([A-Z][A-Za-z0-9&.,'\\- ]{1,60})$"
    );
    private static final Pattern APPLIED_TO_ROLE_AT_COMPANY = Pattern.compile(
            "(?:your application to|you applied (?:for|to))\\s+.+?\\s+at\\s+([A-Za-z0-9&.,'\\- ]{2,45}?)(?:\\s+(?:was sent|has been|\\.|$))",
            Pattern.CASE_INSENSITIVE
    );

    private final TrackedApplicationRepository appRepo;
    private final NotificationService notificationService;
    private final JobMatchingService matchingService;

    @Value("${radar.gmail.email:}")
    private String configuredEmail;

    @Value("${radar.gmail.app-password:}")
    private String configuredAppPassword;

    @Value("${radar.gmail.imap-host:imap.gmail.com}")
    private String imapHost;

    @Value("${radar.gmail.imap-port:993}")
    private int imapPort;

    public GmailIntegrationService(
            TrackedApplicationRepository appRepo,
            NotificationService notificationService,
            JobMatchingService matchingService) {
        this.appRepo = appRepo;
        this.notificationService = notificationService;
        this.matchingService = matchingService;
    }

    public record GmailSyncResult(int emailsScanned, List<DiscoveredJob> discoveredJobs, int applicationsUpdated, String note) {}

    public record ParsedCard(String title, String company, String location) {}

    public GmailSyncResult syncRecentEmails(RadarSettings settings, String overridePassword) {
        String email = firstNonBlank(settings.getGmailEmail(), configuredEmail);
        String appPassword = firstNonBlank(overridePassword, firstNonBlank(settings.getGmailAppPassword(), configuredAppPassword));
        if (appPassword != null) {
            appPassword = appPassword.replaceAll("\\s+", "");
        }

        if (!settings.isGmailImapEnabled() || email == null || appPassword == null) {
            return new GmailSyncResult(0, List.of(), 0, "Gmail IMAP disabled or credentials not configured");
        }

        List<DiscoveredJob> jobs = new ArrayList<>();
        int appUpdates = 0;
        int scanned = 0;

        Properties props = new Properties();
        props.put("mail.store.protocol", "imaps");
        props.put("mail.imaps.host", imapHost);
        props.put("mail.imaps.port", String.valueOf(imapPort));
        props.put("mail.imaps.ssl.enable", "true");
        props.put("mail.imaps.connectiontimeout", "8000");
        props.put("mail.imaps.timeout", "12000");

        try {
            Session session = Session.getInstance(props);
            try (Store store = session.getStore("imaps")) {
                store.connect(imapHost, email, appPassword);
                Folder inbox = store.getFolder("INBOX");
                inbox.open(Folder.READ_ONLY);

                Date since = Date.from(Instant.now().minus(48, ChronoUnit.HOURS));
                Message[] messages = inbox.search(new ReceivedDateTerm(ComparisonTerm.GE, since));
                int start = Math.max(0, messages.length - 40);

                for (int i = messages.length - 1; i >= start; i--) {
                    Message msg = messages[i];
                    scanned++;
                    String subject = safe(msg.getSubject());
                    String from = msg.getFrom() != null && msg.getFrom().length > 0 ? msg.getFrom()[0].toString() : "";
                    String htmlOrText = extractText(msg);
                    String plainText = Jsoup.parse(htmlOrText).text();

                    // Security rule: never store or process OTP / verification emails
                    if (isOtpEmail(subject, plainText)) {
                        continue;
                    }

                    // Check application confirmation/status emails BEFORE job alerts so confirmations don't leak into Job Listings
                    if (isApplicationStatusEmail(from, subject, htmlOrText, plainText)) {
                        if (processApplicationEmail(from, subject, plainText, msg.getSentDate(), settings)) {
                            appUpdates++;
                        }
                    } else if (isJobAlertEmail(from, subject, plainText)) {
                        Instant postedAt = msg.getSentDate() != null ? msg.getSentDate().toInstant() : Instant.now();
                        jobs.addAll(parseJobsFromAlertHtml(from, subject, htmlOrText, postedAt));
                    }
                }
                inbox.close(false);
            }
            return new GmailSyncResult(scanned, jobs, appUpdates, "OK");
        } catch (Exception ex) {
            log.warn("Gmail IMAP sync failed: {}", ex.getMessage());
            return new GmailSyncResult(scanned, jobs, appUpdates, "Error: " + ex.getMessage());
        }
    }

    private boolean isOtpEmail(String subject, String text) {
        String lower = (subject + " " + text).toLowerCase(Locale.ROOT);
        return lower.contains("one-time password") || lower.contains("otp for")
                || lower.contains("verification code") || lower.contains("security code");
    }

    private boolean isApplicationStatusEmail(String from, String subject, String html, String body) {
        String lower = (from + " " + subject + " " + body).toLowerCase(Locale.ROOT);
        String htmlLower = html == null ? "" : html.toLowerCase(Locale.ROOT);
        return htmlLower.contains("email_application_confirmation")
                || lower.contains("your application to ")
                || lower.contains("application was sent to")
                || lower.contains("received your application")
                || (lower.contains("received your") && lower.contains("application"))
                || lower.contains("thank you for applying")
                || lower.contains("under consideration")
                || lower.contains("assessment")
                || lower.contains("interview")
                || lower.contains("not moving forward")
                || lower.contains("unfortunately")
                || lower.contains("offer letter");
    }

    private boolean isJobAlertEmail(String from, String subject, String body) {
        String lower = (from + " " + subject + " " + body).toLowerCase(Locale.ROOT);
        return lower.contains("jobalerts")
                || lower.contains("job alert")
                || (lower.contains("linkedin") && (lower.contains("job") || lower.contains("intern")))
                || lower.contains("applynest") || lower.contains("unstop")
                || lower.contains("wellfound") || lower.contains("internshala")
                || lower.contains("new opportunities") || lower.contains("daily career brief")
                || lower.contains("docs.google.com/forms") || lower.contains("forms.gle/")
                || (lower.contains("placement") && (lower.contains("intern") || lower.contains("2027")));
    }

    public List<DiscoveredJob> parseJobsFromAlertHtml(String from, String subject, String html, Instant postedAt) {
        Document doc = Jsoup.parse(html == null ? "" : html);
        String fromLower = safe(from).toLowerCase(Locale.ROOT);
        String sourceLabel = fromLower.contains("linkedin") ? "LinkedIn Job Alert"
                : fromLower.contains("applynest") ? "ApplyNest Email"
                : "Gmail Job Alert";
        SourceType sourceType = fromLower.contains("linkedin") ? SourceType.LINKEDIN_ALERT : SourceType.GMAIL_DIGEST;

        record LinkCandidate(String url, Element element, String ownText, List<String> childBlocks, String containerText, boolean isGoogleForm) {}

        // Group links by canonical URL (so duplicate LinkedIn jobcard_body + job_posting links collapse into one)
        Map<String, List<LinkCandidate>> byCanonicalUrl = new LinkedHashMap<>();

        for (Element a : doc.select("a[href]")) {
            String text = a.text().replace('\u00a0', ' ').replaceAll("\\s+", " ").trim();
            String href = a.attr("href").trim();
            if (href.isEmpty() || !href.startsWith("http")) continue;
            String lower = text.toLowerCase(Locale.ROOT);
            String hrefLower = href.toLowerCase(Locale.ROOT);

            if (isNonJobDigestLink(lower, hrefLower)) {
                continue;
            }
            boolean isGoogleForm = hrefLower.contains("docs.google.com/forms") || hrefLower.contains("forms.gle/");
            boolean isLinkedInJobView = matchingService.extractLinkedInJobId(href) != null;
            boolean isRoleLink = text.length() >= 4 && text.length() <= 220
                    && (lower.contains("intern") || lower.contains("engineer") || lower.contains("developer")
                    || lower.contains("analyst") || lower.contains("associate") || lower.contains("sde")
                    || lower.contains("2027") || lower.contains("apprentice") || lower.contains("graduate")
                    || lower.contains("trainee") || lower.contains("human resources")
                    || lower.contains("talent acquisition") || lower.contains("recruiter")
                    || lower.contains("people operations") || lower.contains("hrbp")
                    || lower.matches(".*\\bhr\\b.*"));

            if (!isGoogleForm && !isRoleLink && !isLinkedInJobView) {
                continue;
            }

            String canonicalUrl = matchingService.canonicalizeJobUrl(href);
            List<String> blocks = extractStructuredChildBlocks(a);
            String containerText = extractCardContainerText(a);
            byCanonicalUrl.computeIfAbsent(canonicalUrl, k -> new ArrayList<>())
                    .add(new LinkCandidate(canonicalUrl, a, text, blocks, containerText, isGoogleForm));
        }

        List<DiscoveredJob> found = new ArrayList<>();
        for (Map.Entry<String, List<LinkCandidate>> entry : byCanonicalUrl.entrySet()) {
            String canonicalUrl = entry.getKey();
            List<LinkCandidate> group = entry.getValue();
            boolean isGoogleForm = group.stream().anyMatch(LinkCandidate::isGoogleForm);

            String shortTitle = null;
            String fullCardText = null;
            String structuredCompany = null;
            String structuredLocation = null;

            for (LinkCandidate lc : group) {
                if (lc.childBlocks().size() >= 2) {
                    String firstBlock = lc.childBlocks().get(0);
                    for (int b = 1; b < lc.childBlocks().size(); b++) {
                        String blk = lc.childBlocks().get(b);
                        if (blk.contains("·") || blk.contains("•")) {
                            String[] parts = blk.split("[·•]", 2);
                            String comp = cleanCompany(parts[0]);
                            String loc = cleanLocation(parts[1]);
                            if (!comp.isEmpty() && !firstBlock.isEmpty()) {
                                shortTitle = firstBlock;
                                structuredCompany = comp;
                                structuredLocation = loc;
                                break;
                            }
                        }
                    }
                }
                if (lc.ownText().contains("·") || lc.ownText().contains("•")) {
                    if (fullCardText == null || lc.ownText().length() > fullCardText.length()) {
                        fullCardText = lc.ownText();
                    }
                } else if (!lc.ownText().isEmpty()) {
                    if (shortTitle == null || lc.ownText().length() < shortTitle.length()) {
                        shortTitle = lc.ownText();
                    }
                }
                if (fullCardText == null && lc.containerText() != null && (lc.containerText().contains("·") || lc.containerText().contains("•"))) {
                    fullCardText = lc.containerText();
                }
            }

            if (isGoogleForm && (shortTitle == null || shortTitle.length() < 4 || shortTitle.toLowerCase(Locale.ROOT).startsWith("http"))) {
                shortTitle = subject.isBlank() ? "Google Form Application" : subject;
            }

            ParsedCard parsed;
            if (structuredCompany != null && !structuredCompany.isEmpty()) {
                parsed = new ParsedCard(shortTitle, structuredCompany,
                        (structuredLocation == null || structuredLocation.isBlank()) ? null : structuredLocation);
            } else {
                String fallbackCard = fullCardText != null ? fullCardText : (shortTitle != null ? shortTitle : "");
                parsed = parseLinkedInOrDigestText(shortTitle, fallbackCard, null, null, subject);
            }

            String title = parsed.title();
            if (title == null || title.isBlank() || title.length() < 4) continue;
            if (!isGoogleForm && !isRoleTitleCandidate(title)) continue;

            String company = (parsed.company() == null || parsed.company().isBlank())
                    ? "Company in Email"
                    : parsed.company();
            String location = (parsed.location() == null || parsed.location().isBlank())
                    ? inferEmailLocation(group.get(0).containerText(), subject)
                    : parsed.location();

            String snippet = isGoogleForm
                    ? redactDigits("Google Form from Email: " + subject)
                    : redactDigits(sourceLabel + " — " + company + " · " + location);

            found.add(new DiscoveredJob(
                    canonicalUrl,
                    company,
                    title,
                    location,
                    null,
                    "Verify in email / portal",
                    null,
                    snippet,
                    sourceType,
                    isGoogleForm ? "Gmail Google Form" : sourceLabel,
                    canonicalUrl,
                    postedAt != null ? postedAt : Instant.now(),
                    null
            ));
            if (found.size() >= 25) break;
        }
        return found;
    }

    public static ParsedCard parseLinkedInOrDigestText(
            String shortTitle,
            String fullCardText,
            String currentCompany,
            String currentLocation,
            String subject) {
        String cleanShort = cleanSpaces(shortTitle);
        String cleanFull = cleanSpaces(fullCardText);

        // Pattern 1: LinkedIn card text with middot: "<Title> <Company> · <Location> [Easy Apply | Actively recruiting | 4 connections]"
        if (cleanFull.contains("·") || cleanFull.contains("•")) {
            String[] dotParts = cleanFull.split("[·•]", 2);
            String left = dotParts[0].trim();
            String loc = cleanLocation(dotParts[1]);

            String role = null;
            String comp = null;

            if (!cleanShort.isEmpty() && !cleanShort.contains("·") && !cleanShort.contains("•")
                    && left.toLowerCase(Locale.ROOT).startsWith(cleanShort.toLowerCase(Locale.ROOT))
                    && left.length() > cleanShort.length() + 1) {
                role = cleanShort;
                comp = cleanCompany(left.substring(cleanShort.length()));
            } else {
                Matcher roleSplit = TITLE_ROLE_SPLIT_PATTERN.matcher(left);
                if (roleSplit.matches()) {
                    role = roleSplit.group(1).trim();
                    comp = cleanCompany(roleSplit.group(2));
                } else {
                    int atIdx = left.lastIndexOf(" at ");
                    if (atIdx > 3) {
                        role = left.substring(0, atIdx).trim();
                        comp = cleanCompany(left.substring(atIdx + 4));
                    } else {
                        role = cleanShort.isEmpty() ? left : cleanShort;
                    }
                }
            }

            if (role != null && !role.isBlank()) {
                return new ParsedCard(
                        role,
                        (comp == null || comp.isBlank()) ? validExistingCompany(currentCompany) : comp,
                        loc.isBlank() ? validExistingLocation(currentLocation) : loc
                );
            }
        }

        String baseTitle = !cleanShort.isEmpty() ? cleanShort : cleanFull;

        // Pattern 2: "<Role> at <Company>"
        int atIdx = baseTitle.indexOf(" at ");
        if (atIdx > 3) {
            String role = baseTitle.substring(0, atIdx).trim();
            String comp = cleanCompany(baseTitle.substring(atIdx + 4));
            if (!comp.isEmpty()) {
                return new ParsedCard(role, comp, validExistingLocation(currentLocation));
            }
        }

        // Pattern 3: ApplyNest-style concatenated "<Role> Internship <Company>" when company missing
        if (baseTitle.matches("(?i).+\\bInternship\\s+[A-Z].+")) {
            Matcher m = Pattern.compile("^(.+?\\bInternship)\\s+([A-Z][A-Za-z0-9&.,'\\- ]{1,60})$").matcher(baseTitle);
            if (m.matches()) {
                return new ParsedCard(m.group(1).trim(), cleanCompany(m.group(2)), validExistingLocation(currentLocation));
            }
        }

        // Only match subject's "at <Company>" if the role title itself matches the subject's role prefix
        String subjectCompany = companyIfSubjectMatchesRole(baseTitle, subject);
        String resolvedCompany = subjectCompany != null ? subjectCompany : validExistingCompany(currentCompany);
        return new ParsedCard(baseTitle, resolvedCompany, validExistingLocation(currentLocation));
    }

    private static String companyIfSubjectMatchesRole(String roleTitle, String subject) {
        if (subject == null || !subject.contains(" at ") || roleTitle == null) return null;
        int idx = subject.indexOf(" at ");
        String subjRole = subject.substring(0, idx).trim().toLowerCase(Locale.ROOT);
        String subjComp = cleanCompany(subject.substring(idx + 4).split("[-|]")[0]);
        if (!subjRole.isEmpty() && !subjComp.isEmpty()
                && roleTitle.toLowerCase(Locale.ROOT).contains(subjRole)) {
            return subjComp;
        }
        return null;
    }

    private boolean isNonJobDigestLink(String lower, String hrefLower) {
        if (lower.isEmpty()) return true;
        if (lower.startsWith("hi ") || lower.contains("this is based on your alert")
                || lower.contains("is hiring for a ") || lower.contains("unsubscribe")
                || lower.contains("manage") || lower.contains("view all")
                || lower.contains("view jobs") || lower.contains("privacy")
                || lower.contains("see more jobs") || lower.contains("apply now")
                || lower.contains("reactivate premium") || lower.equals("help")) {
            return true;
        }
        return hrefLower.contains("/jobs/search") || hrefLower.contains("linkedin.com/company/")
                || hrefLower.contains("linkedin.com/in/") || hrefLower.contains("linkedin.com/premium")
                || hrefLower.contains("linkedin.com/help") || hrefLower.contains("email_application_confirmation");
    }

    private boolean isRoleTitleCandidate(String title) {
        String lower = title.toLowerCase(Locale.ROOT);
        return lower.contains("intern") || lower.contains("engineer") || lower.contains("developer")
                || lower.contains("analyst") || lower.contains("associate") || lower.contains("sde")
                || lower.contains("2027") || lower.contains("apprentice") || lower.contains("graduate")
                || lower.contains("trainee") || lower.contains("human resources")
                || lower.contains("talent acquisition") || lower.contains("recruiter")
                || lower.contains("people operations") || lower.contains("people support")
                || lower.contains("hrbp") || lower.matches(".*\\bhr\\b.*");
    }

    private List<String> extractStructuredChildBlocks(Element a) {
        List<String> blocks = new ArrayList<>();
        for (Element child : a.select("p, div, h1, h2, h3, h4, span")) {
            String t = cleanSpaces(child.ownText());
            if (!t.isEmpty() && (blocks.isEmpty() || !blocks.get(blocks.size() - 1).equals(t))) {
                blocks.add(t);
            }
        }
        return blocks;
    }

    private String extractCardContainerText(Element a) {
        Element parent = a.parent();
        for (int depth = 0; depth < 3 && parent != null; depth++, parent = parent.parent()) {
            String t = cleanSpaces(parent.text());
            if (t.length() >= 15 && t.length() <= 260 && (t.contains("·") || t.contains("•"))) {
                return t;
            }
        }
        return null;
    }

    private String inferEmailLocation(String containerText, String subject) {
        String combined = ((containerText == null ? "" : containerText) + " " + safe(subject)).toLowerCase(Locale.ROOT);
        if (combined.contains("bengaluru") || combined.contains("bangalore")) return "Bengaluru, India";
        if (combined.contains("hyderabad")) return "Hyderabad, India";
        if (combined.contains("chennai")) return "Chennai, India";
        if (combined.contains("pune")) return "Pune, India";
        if (combined.contains("mumbai")) return "Mumbai, India";
        if (combined.contains("gurugram") || combined.contains("gurgaon") || combined.contains("noida")) return "Delhi NCR, India";
        if (combined.contains("remote") && combined.contains("india")) return "India (Remote)";
        return "India (Verify in email)";
    }

    private static String cleanCompany(String raw) {
        if (raw == null) return "";
        String cleaned = BADGE_TAIL_PATTERN.matcher(cleanSpaces(raw)).replaceAll("").trim();
        return cleaned.length() > 120 ? cleaned.substring(0, 120).trim() : cleaned;
    }

    private static String cleanLocation(String raw) {
        if (raw == null) return "";
        String cleaned = BADGE_TAIL_PATTERN.matcher(cleanSpaces(raw)).replaceAll("").trim();
        return cleaned.length() > 180 ? cleaned.substring(0, 180).trim() : cleaned;
    }

    private static String validExistingCompany(String comp) {
        if (comp == null || comp.isBlank() || "Discovered via Email".equalsIgnoreCase(comp.trim())) {
            return null;
        }
        return comp.trim();
    }

    private static String validExistingLocation(String loc) {
        if (loc == null || loc.isBlank() || "India (See email / form)".equalsIgnoreCase(loc.trim())) {
            return null;
        }
        return loc.trim();
    }

    private static String cleanSpaces(String s) {
        return s == null ? "" : s.replace('\u00a0', ' ').replaceAll("\\s+", " ").trim();
    }

    private boolean processApplicationEmail(String from, String subject, String body, Date sentDate, RadarSettings settings) {
        String lower = (subject + " " + body).toLowerCase(Locale.ROOT);
        ApplicationStatus nextStatus = ApplicationStatus.APPLIED;
        if (lower.contains("offer")) {
            nextStatus = ApplicationStatus.OFFER;
        } else if (lower.contains("interview") || lower.contains("schedule a call")) {
            nextStatus = ApplicationStatus.INTERVIEW;
        } else if (lower.contains("assessment") || lower.contains("coding challenge") || lower.contains("hackerrank")) {
            nextStatus = ApplicationStatus.ASSESSMENT;
        } else if (lower.contains("under consideration") || lower.contains("reviewing")) {
            nextStatus = ApplicationStatus.UNDER_CONSIDERATION;
        } else if (lower.contains("unfortunately") || lower.contains("not moving forward") || lower.contains("regret")) {
            nextStatus = ApplicationStatus.REJECTED;
        }

        String company = extractCompanyName(from, subject, body);
        if (company.isBlank()) return false;

        TrackedApplication app = appRepo.findFirstByCompanyIgnoreCaseOrderByUpdatedAtDesc(company)
                .orElseGet(() -> {
                    TrackedApplication created = new TrackedApplication();
                    created.setCompany(company);
                    created.setRoleTitle(subject.length() > 120 ? subject.substring(0, 120) : subject);
                    created.setSource("Gmail Sync");
                    created.setAppliedAt(sentDate != null ? sentDate.toInstant() : Instant.now());
                    return created;
                });

        app.setStatus(nextStatus);
        app.setLastEmailAt(sentDate != null ? sentDate.toInstant() : Instant.now());
        app.setLastUpdateNote(redactDigits(subject));
        TrackedApplication saved = appRepo.save(app);
        notificationService.notifyApplicationUpdate(saved, "Synced from Gmail: " + redactDigits(subject), settings);
        return true;
    }

    private String extractCompanyName(String from, String subject, String body) {
        String combined = subject + " " + body;
        Matcher li = APPLIED_TO_ROLE_AT_COMPANY.matcher(combined);
        if (li.find()) return li.group(1).trim();

        Matcher m = Pattern.compile("your\\s+([A-Z][A-Za-z0-9&.\\- ]{1,30})\\s+(?:job\\s+)?application", Pattern.CASE_INSENSITIVE)
                .matcher(combined);
        if (m.find()) return m.group(1).trim();
        int at = from.indexOf('@');
        if (at > 0) {
            String domain = from.substring(at + 1).replace(">", "").trim();
            String[] parts = domain.split("\\.");
            if (parts.length >= 2 && !parts[0].contains("greenhouse") && !parts[0].contains("workday") && !parts[0].contains("linkedin")) {
                return capitalize(parts[0]);
            }
        }
        return "";
    }

    private String redactDigits(String input) {
        if (input == null) return "";
        return OTP_DIGITS.matcher(input).replaceAll("****");
    }

    private String extractText(Part part) throws Exception {
        if (part.isMimeType("text/*")) {
            Object content = part.getContent();
            return content == null ? "" : content.toString();
        }
        if (part.isMimeType("multipart/*")) {
            MimeMultipart mp = (MimeMultipart) part.getContent();
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < mp.getCount(); i++) {
                sb.append(extractText(mp.getBodyPart(i))).append("\n");
            }
            return sb.toString();
        }
        return "";
    }

    private String safe(String s) {
        return s == null ? "" : s;
    }

    private String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a.trim();
        if (b != null && !b.isBlank()) return b.trim();
        return null;
    }

    private String capitalize(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
