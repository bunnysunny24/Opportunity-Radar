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

    private final TrackedApplicationRepository appRepo;
    private final NotificationService notificationService;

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
            NotificationService notificationService) {
        this.appRepo = appRepo;
        this.notificationService = notificationService;
    }

    public record GmailSyncResult(int emailsScanned, List<DiscoveredJob> discoveredJobs, int applicationsUpdated, String note) {}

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

                    if (isJobAlertEmail(from, subject, plainText)) {
                        jobs.addAll(extractJobsFromAlertEmail(from, subject, htmlOrText, msg.getSentDate()));
                    } else if (isApplicationStatusEmail(from, subject, plainText)) {
                        if (processApplicationEmail(from, subject, plainText, msg.getSentDate(), settings)) {
                            appUpdates++;
                        }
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

    private boolean isJobAlertEmail(String from, String subject, String body) {
        String lower = (from + " " + subject + " " + body).toLowerCase(Locale.ROOT);
        return lower.contains("jobalerts") || (lower.contains("linkedin") && lower.contains("job"))
                || lower.contains("applynest") || lower.contains("unstop")
                || lower.contains("wellfound") || lower.contains("internshala")
                || lower.contains("new opportunities") || lower.contains("daily career brief")
                || lower.contains("docs.google.com/forms") || lower.contains("forms.gle/")
                || (lower.contains("placement") && (lower.contains("intern") || lower.contains("2027")));
    }

    private boolean isApplicationStatusEmail(String from, String subject, String body) {
        String lower = (from + " " + subject + " " + body).toLowerCase(Locale.ROOT);
        return lower.contains("received your application")
                || lower.contains("received your") && lower.contains("application")
                || lower.contains("thank you for applying")
                || lower.contains("under consideration")
                || lower.contains("assessment")
                || lower.contains("interview")
                || lower.contains("not moving forward")
                || lower.contains("unfortunately")
                || lower.contains("offer letter");
    }

    private List<DiscoveredJob> extractJobsFromAlertEmail(String from, String subject, String html, Date sentDate) {
        List<DiscoveredJob> found = new ArrayList<>();
        Document doc = Jsoup.parse(html);
        Instant postedAt = sentDate != null ? sentDate.toInstant() : Instant.now();
        String sourceLabel = from.toLowerCase(Locale.ROOT).contains("linkedin") ? "LinkedIn Job Alert"
                : from.toLowerCase(Locale.ROOT).contains("applynest") ? "ApplyNest Email"
                : "Gmail Job Alert";
        SourceType sourceType = from.toLowerCase(Locale.ROOT).contains("linkedin")
                ? SourceType.LINKEDIN_ALERT : SourceType.GMAIL_DIGEST;

        for (Element a : doc.select("a[href]")) {
            String text = a.text().trim();
            String href = a.attr("href").trim();
            if (href.isEmpty() || !href.startsWith("http")) continue;
            String lower = text.toLowerCase(Locale.ROOT);
            String hrefLower = href.toLowerCase(Locale.ROOT);
            if (lower.contains("unsubscribe") || lower.contains("manage") || lower.contains("view all") || lower.contains("privacy")) {
                continue;
            }
            boolean isGoogleForm = hrefLower.contains("docs.google.com/forms") || hrefLower.contains("forms.gle/");
            boolean isRoleLink = text.length() >= 5 && text.length() <= 140
                    && (lower.contains("intern") || lower.contains("engineer") || lower.contains("developer")
                    || lower.contains("analyst") || lower.contains("associate") || lower.contains("sde")
                    || lower.contains("2027") || lower.contains("apprentice"));

            if (isGoogleForm || isRoleLink) {
                String roleTitle = isGoogleForm && (text.length() < 5 || lower.startsWith("http"))
                        ? (subject.isBlank() ? "Google Form Application" : subject)
                        : text;
                String company = guessCompanyFromEmailText(roleTitle, subject);
                found.add(new DiscoveredJob(
                        href,
                        company,
                        roleTitle,
                        "India (See email / form)",
                        null,
                        "Verify in form / email",
                        null,
                        redactDigits("Extracted from " + (isGoogleForm ? "Google Form in Email" : sourceLabel) + ": " + subject),
                        sourceType,
                        isGoogleForm ? "Gmail Google Form" : sourceLabel,
                        href,
                        postedAt,
                        null
                ));
                if (found.size() >= 20) break;
            }
        }
        return found;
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
        Matcher m = Pattern.compile("your\\s+([A-Z][A-Za-z0-9&.\\- ]{1,30})\\s+(?:job\\s+)?application", Pattern.CASE_INSENSITIVE)
                .matcher(subject + " " + body);
        if (m.find()) return m.group(1).trim();
        int at = from.indexOf('@');
        if (at > 0) {
            String domain = from.substring(at + 1).replace(">", "").trim();
            String[] parts = domain.split("\\.");
            if (parts.length >= 2 && !parts[0].contains("greenhouse") && !parts[0].contains("workday")) {
                return capitalize(parts[0]);
            }
        }
        return "";
    }

    private String guessCompanyFromEmailText(String linkText, String subject) {
        if (linkText.contains(" at ")) {
            return linkText.substring(linkText.indexOf(" at ") + 4).trim();
        }
        if (subject.contains(" at ")) {
            return subject.substring(subject.indexOf(" at ") + 4).split("[-|]")[0].trim();
        }
        return "Discovered via Email";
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
