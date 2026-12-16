package com.bhavashesh.radar.service;

import com.bhavashesh.radar.model.*;
import com.bhavashesh.radar.repository.JobOpportunityRepository;
import com.bhavashesh.radar.repository.NotificationEventRepository;
import com.bhavashesh.radar.repository.RadarSettingsRepository;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationEventRepository notificationRepo;
    private final JobOpportunityRepository jobRepo;
    private final RadarSettingsRepository settingsRepo;
    private final JavaMailSender mailSender;
    private final RestClient restClient;
    private final WebPushService webPushService;
    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${spring.mail.password:}")
    private String mailPassword;

    @Value("${radar.notifications.ntfy-enabled:false}")
    private boolean envNtfyEnabled;

    @Value("${radar.notifications.ntfy-server-url:https://ntfy.sh}")
    private String envNtfyServerUrl;

    @Value("${radar.notifications.ntfy-topic:}")
    private String envNtfyTopic;

    @Value("${radar.notifications.resend-api-key:}")
    private String resendApiKey;

    @Value("${radar.notifications.resend-from:Opportunity Radar <onboarding@resend.dev>}")
    private String resendFrom;

    @Value("${radar.notifications.telegram-enabled:false}")
    private boolean envTelegramEnabled;

    @Value("${radar.notifications.telegram-bot-token:}")
    private String envTelegramBotToken;

    @Value("${radar.notifications.telegram-chat-id:}")
    private String envTelegramChatId;

    public NotificationService(
            NotificationEventRepository notificationRepo,
            JobOpportunityRepository jobRepo,
            RadarSettingsRepository settingsRepo,
            ObjectProvider<JavaMailSender> mailSenderProvider,
            RestClient restClient,
            WebPushService webPushService) {
        this.notificationRepo = notificationRepo;
        this.jobRepo = jobRepo;
        this.settingsRepo = settingsRepo;
        this.mailSender = mailSenderProvider.getIfAvailable();
        this.restClient = restClient;
        this.webPushService = webPushService;
    }

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(0L);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(e -> emitters.remove(emitter));
        try {
            emitter.send(SseEmitter.event().name("connected").data(Map.of("status", "connected", "at", Instant.now().toString())));
        } catch (IOException e) {
            emitters.remove(emitter);
        }
        return emitter;
    }

    public void broadcastEvent(String eventName, Object payload) {
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name(eventName).data(payload));
            } catch (Exception e) {
                emitters.remove(emitter);
            }
        }
    }

    public void notifyNewJob(JobOpportunity job, RadarSettings settings) {
        String title = job.getCompany() + " — " + job.getTitle();
        String message = String.format("%s · %s · %s · Match %d%% (%s)",
                job.getJobType(), job.getLocation(), job.getSourceName(), job.getMatchScore(), job.getMatchReasons());

        NotificationEvent event = new NotificationEvent();
        event.setType(NotificationType.NEW_JOB);
        event.setTitle(title);
        event.setMessage(message);
        event.setCompany(job.getCompany());
        event.setJobId(job.getId());
        event.setApplyUrl(job.getApplyUrl());
        event.setChannel(settings.isDesktopPushEnabled() ? "WEB_PUSH" : "IN_APP");

        if (settings.isEmailAlertsEnabled() && job.isRelevantForUser()) {
            boolean sent = sendJobAlertEmail(job, settings);
            event.setEmailSent(sent);
        }

        if (isNtfyActive(settings) && job.isRelevantForUser()) {
            sendNtfyPush(
                    "New " + job.getJobType().name().replace('_', ' ') + ": " + job.getCompany(),
                    job.getTitle() + " · " + job.getLocation() + " (" + job.getSourceName() + ")",
                    job.getApplyUrl(),
                    "urgent",
                    settings
            );
        }

        if (isTelegramActive(settings) && job.isRelevantForUser()) {
            String tgText = String.format(
                    "🚀 *New %s Opening*\n*%s* — %s\n📍 %s\n🎓 %s\n🔎 %s",
                    escapeMarkdown(job.getJobType().name().replace('_', ' ')),
                    escapeMarkdown(job.getCompany()),
                    escapeMarkdown(job.getTitle()),
                    escapeMarkdown(job.getLocation()),
                    escapeMarkdown(nonNull(job.getEligibility())),
                    escapeMarkdown(job.getSourceName())
            );
            sendTelegramPush(tgText, job.getApplyUrl(), settings, null);
        }

        if (settings.isDesktopPushEnabled()) {
            webPushService.sendToAllSubscribers(
                    title,
                    String.format("%s · %s · %s", job.getJobType().name().replace('_', ' '), job.getLocation(), job.getSourceName()),
                    job.getApplyUrl()
            );
        }

        NotificationEvent saved = notificationRepo.save(event);
        broadcastEvent("new_job", saved);
    }

    public void notifyApplicationUpdate(TrackedApplication app, String summary, RadarSettings settings) {
        NotificationEvent event = new NotificationEvent();
        event.setType(NotificationType.APPLICATION_UPDATE);
        event.setTitle("Application Update: " + app.getCompany() + " — " + app.getRoleTitle());
        event.setMessage("Status: " + app.getStatus() + " · " + summary);
        event.setCompany(app.getCompany());
        event.setApplyUrl(app.getApplyUrl());
        event.setChannel("IN_APP");

        if (settings.isEmailAlertsEnabled()) {
            boolean sent = sendSimpleEmail(
                    resolveAlertEmail(settings),
                    "[Opportunity Radar] Application Update: " + app.getCompany(),
                    "<h3>" + escapeHtml(app.getCompany()) + " — " + escapeHtml(app.getRoleTitle()) + "</h3>"
                            + "<p><strong>Status:</strong> " + app.getStatus() + "</p>"
                            + "<p>" + escapeHtml(summary) + "</p>",
                    settings
            );
            event.setEmailSent(sent);
        }

        if (settings.isDesktopPushEnabled()) {
            webPushService.sendToAllSubscribers(
                    "App Update: " + app.getCompany() + " (" + app.getStatus() + ")",
                    app.getRoleTitle() + " · " + summary,
                    app.getApplyUrl()
            );
        }

        if (isNtfyActive(settings)) {
            sendNtfyPush(
                    "App Update: " + app.getCompany() + " (" + app.getStatus() + ")",
                    app.getRoleTitle() + " · " + summary,
                    app.getApplyUrl(),
                    "high",
                    settings
            );
        }

        if (isTelegramActive(settings)) {
            String tgText = String.format(
                    "📩 *Application Update*\n*%s* — %s\nStatus: *%s*\n%s",
                    escapeMarkdown(app.getCompany()),
                    escapeMarkdown(app.getRoleTitle()),
                    escapeMarkdown(app.getStatus().name()),
                    escapeMarkdown(summary)
            );
            sendTelegramPush(tgText, app.getApplyUrl(), settings, null);
        }

        NotificationEvent saved = notificationRepo.save(event);
        broadcastEvent("application_update", saved);
    }

    @Scheduled(cron = "${radar.scheduler.digest-cron:0 0 8 * * *}")
    public void sendDailyDigest() {
        RadarSettings settings = settingsRepo.findById(1L).orElse(null);
        if (settings == null || !settings.isDailyDigestEnabled()) {
            return;
        }
        Instant since = Instant.now().minus(24, ChronoUnit.HOURS);
        List<JobOpportunity> recent = jobRepo.findByDiscoveredAtAfterOrderByDiscoveredAtDesc(since)
                .stream()
                .filter(JobOpportunity::isRelevantForUser)
                .limit(25)
                .toList();

        if (recent.isEmpty()) {
            return;
        }

        StringBuilder html = new StringBuilder("<h2>Opportunity Radar — Daily Digest</h2>");
        html.append("<p>").append(recent.size()).append(" matching opportunities discovered in the last 24 hours:</p><ul>");
        for (JobOpportunity job : recent) {
            html.append("<li><strong>").append(escapeHtml(job.getCompany())).append("</strong> — ")
                    .append(escapeHtml(job.getTitle())).append(" (").append(job.getJobType()).append(", ")
                    .append(escapeHtml(job.getLocation())).append(") · <a href=\"")
                    .append(escapeHtml(job.getApplyUrl())).append("\">Apply directly</a></li>");
        }
        html.append("</ul>");

        boolean sent = sendSimpleEmail(
                resolveAlertEmail(settings),
                "[Opportunity Radar] Daily Digest: " + recent.size() + " new opportunities",
                html.toString(),
                settings
        );

        NotificationEvent digestEvent = new NotificationEvent();
        digestEvent.setType(NotificationType.DIGEST);
        digestEvent.setTitle("Daily Digest: " + recent.size() + " matching jobs in last 24h");
        digestEvent.setMessage(sent ? "Consolidated digest emailed." : "Consolidated digest logged in-app (SMTP not configured).");
        digestEvent.setChannel("EMAIL");
        digestEvent.setEmailSent(sent);
        notificationRepo.save(digestEvent);
    }

    public record EmailDeliveryResult(boolean sent, String recipient, String error) {}

    public EmailDeliveryResult sendTestEmailDetailed(String targetEmail, RadarSettings settings) {
        String recipient = (targetEmail != null && !targetEmail.isBlank()) ? targetEmail.trim() : resolveAlertEmail(settings);
        return sendEmailInternal(
                recipient,
                "[Opportunity Radar] Test Alert — Email Notifications Ready",
                "<h2>Opportunity Radar is connected!</h2><p>You will receive real-time alerts here whenever a new matching internship or graduate opening is discovered.</p>",
                settings
        );
    }

    public boolean sendTestEmail(String targetEmail) {
        RadarSettings settings = settingsRepo.findById(1L).orElseGet(RadarSettings::new);
        return sendTestEmailDetailed(targetEmail, settings).sent();
    }

    public boolean sendTestNtfy(String serverUrl, String topic) {
        RadarSettings temp = new RadarSettings();
        temp.setNtfyEnabled(true);
        temp.setNtfyServerUrl(serverUrl);
        temp.setNtfyTopic(topic);
        return sendNtfyPush(
                "Opportunity Radar Phone Alerts Active",
                "Urgent priority push active for India Internships & 2027 Passout openings.",
                null,
                "urgent",
                temp
        );
    }

    public boolean sendTestTelegram(String chatId, String overrideBotToken) {
        RadarSettings temp = new RadarSettings();
        temp.setTelegramEnabled(true);
        temp.setTelegramChatId(chatId);
        return sendTelegramPush(
                "🔔 *Opportunity Radar Connected!*\nInstant Doze-mode push alerts are active for India Internships & 2027 Passouts.",
                null,
                temp,
                overrideBotToken
        );
    }

    private boolean isTelegramActive(RadarSettings settings) {
        boolean enabled = settings.isTelegramEnabled() || envTelegramEnabled;
        String token = resolveTelegramToken(null);
        String chatId = resolveTelegramChatId(settings);
        return enabled && !token.isBlank() && !chatId.isBlank();
    }

    private String resolveTelegramToken(String overrideToken) {
        if (overrideToken != null && !overrideToken.isBlank()) return overrideToken.trim();
        return envTelegramBotToken == null ? "" : envTelegramBotToken.trim();
    }

    private String resolveTelegramChatId(RadarSettings settings) {
        if (settings.getTelegramChatId() != null && !settings.getTelegramChatId().isBlank()) {
            return settings.getTelegramChatId().trim();
        }
        return envTelegramChatId == null ? "" : envTelegramChatId.trim();
    }

    private boolean sendTelegramPush(String text, String applyUrl, RadarSettings settings, String overrideToken) {
        String token = resolveTelegramToken(overrideToken);
        String chatId = resolveTelegramChatId(settings);
        if (token.isBlank() || chatId.isBlank()) return false;
        String url = "https://api.telegram.org/bot" + token + "/sendMessage";
        try {
            Map<String, Object> body;
            if (applyUrl != null && !applyUrl.isBlank()) {
                body = Map.of(
                        "chat_id", chatId,
                        "text", text,
                        "parse_mode", "Markdown",
                        "disable_web_page_preview", true,
                        "reply_markup", Map.of(
                                "inline_keyboard", List.of(List.of(Map.of("text", "Apply Now ↗", "url", applyUrl)))
                        )
                );
            } else {
                body = Map.of(
                        "chat_id", chatId,
                        "text", text,
                        "parse_mode", "Markdown"
                );
            }
            restClient.post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (Exception ex) {
            log.warn("Failed to send Telegram push: {}", ex.getMessage());
            return false;
        }
    }

    private String escapeMarkdown(String s) {
        if (s == null) return "";
        return s.replace("_", "\\_").replace("*", "\\*").replace("`", "\\`").replace("[", "\\[");
    }

    private boolean isNtfyActive(RadarSettings settings) {
        boolean enabled = settings.isNtfyEnabled() || envNtfyEnabled;
        String topic = resolveNtfyTopic(settings);
        return enabled && topic != null && !topic.isBlank();
    }

    private String resolveNtfyTopic(RadarSettings settings) {
        if (settings.getNtfyTopic() != null && !settings.getNtfyTopic().isBlank()) {
            return settings.getNtfyTopic().trim();
        }
        return envNtfyTopic == null ? "" : envNtfyTopic.trim();
    }

    private String resolveNtfyServer(RadarSettings settings) {
        String base = (settings.getNtfyServerUrl() != null && !settings.getNtfyServerUrl().isBlank())
                ? settings.getNtfyServerUrl().trim()
                : envNtfyServerUrl;
        if (base == null || base.isBlank()) base = "https://ntfy.sh";
        return base.replaceAll("/+$", "");
    }

    private boolean sendNtfyPush(String title, String body, String applyUrl, String priority, RadarSettings settings) {
        String topic = resolveNtfyTopic(settings);
        if (topic.isBlank()) return false;
        String url = resolveNtfyServer(settings) + "/" + topic;
        try {
            var spec = restClient.post()
                    .uri(url)
                    .header("Title", title)
                    .header("Priority", priority == null ? "default" : priority)
                    .header("Tags", "briefcase,bell");
            if (applyUrl != null && !applyUrl.isBlank()) {
                spec = spec
                        .header("Click", applyUrl)
                        .header("Actions", "view, Apply Now, " + applyUrl);
            }
            spec.body(body).retrieve().toBodilessEntity();
            return true;
        } catch (Exception ex) {
            log.warn("Failed to send ntfy phone push to {}: {}", url, ex.getMessage());
            return false;
        }
    }

    private boolean sendJobAlertEmail(JobOpportunity job, RadarSettings settings) {
        String recipient = resolveAlertEmail(settings);
        if (recipient == null || recipient.isBlank()) {
            return false;
        }
        String subject = String.format("[New %s] %s — %s (%s)",
                job.getJobType(), job.getCompany(), job.getTitle(), job.getLocation());
        String html = "<div style=\"font-family:Segoe UI,Arial,sans-serif;max-width:600px\">"
                + "<h2 style=\"margin-bottom:4px\">" + escapeHtml(job.getCompany()) + " — " + escapeHtml(job.getTitle()) + "</h2>"
                + "<p style=\"color:#475569;margin-top:0\">" + job.getJobType() + " · " + escapeHtml(job.getLocation())
                + " · Source: " + escapeHtml(job.getSourceName()) + "</p>"
                + "<p><strong>Eligibility:</strong> " + escapeHtml(nonNull(job.getEligibility())) + "<br>"
                + "<strong>Match (" + job.getMatchScore() + "%):</strong> " + escapeHtml(nonNull(job.getMatchReasons())) + "</p>"
                + (job.getDescriptionSnippet() != null ? "<p>" + escapeHtml(job.getDescriptionSnippet()) + "</p>" : "")
                + "<p><a href=\"" + escapeHtml(job.getApplyUrl()) + "\" style=\"display:inline-block;padding:10px 18px;background:#2563eb;color:#fff;text-decoration:none;border-radius:6px\">Apply Directly</a></p>"
                + "</div>";
        return sendSimpleEmail(recipient, subject, html, settings);
    }

    private boolean sendSimpleEmail(String to, String subject, String htmlBody, RadarSettings settings) {
        return sendEmailInternal(to, subject, htmlBody, settings).sent();
    }

    private EmailDeliveryResult sendEmailInternal(String to, String subject, String htmlBody, RadarSettings settings) {
        if (to == null || to.isBlank()) {
            return new EmailDeliveryResult(false, "", "Enter an Alert Email Address in Settings first.");
        }
        String activeResendKey = firstNonBlank(settings != null ? settings.getResendApiKey() : null, resendApiKey);
        if (activeResendKey != null) {
            try {
                restClient.post()
                        .uri("https://api.resend.com/emails")
                        .header("Authorization", "Bearer " + activeResendKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of(
                                "from", resendFrom,
                                "to", List.of(to.trim()),
                                "subject", subject,
                                "html", htmlBody
                        ))
                        .retrieve()
                        .toBodilessEntity();
                return new EmailDeliveryResult(true, to.trim(), "");
            } catch (Exception ex) {
                log.warn("Resend HTTPS email failed for {}: {}", to, ex.getMessage());
                return new EmailDeliveryResult(false, to.trim(), "Resend API error: " + ex.getMessage());
            }
        }

        String smtpUser = firstNonBlank(settings != null ? settings.getGmailEmail() : null, mailUsername);
        String smtpPass = firstNonBlank(settings != null ? settings.getGmailAppPassword() : null, mailPassword);
        if (smtpUser == null || smtpPass == null) {
            return new EmailDeliveryResult(false, to.trim(),
                    "Email credentials missing: enter Gmail Address + 16-char Google App Password (for local/SMTP) OR a free Resend API Key (for Render Free).");
        }
        try {
            JavaMailSenderImpl dynamicSender = new JavaMailSenderImpl();
            dynamicSender.setHost("smtp.gmail.com");
            dynamicSender.setPort(587);
            dynamicSender.setUsername(smtpUser);
            dynamicSender.setPassword(smtpPass.replaceAll("\\s+", ""));
            var props = dynamicSender.getJavaMailProperties();
            props.put("mail.smtp.auth", "true");
            props.put("mail.smtp.starttls.enable", "true");
            props.put("mail.smtp.connectiontimeout", "5000");
            props.put("mail.smtp.timeout", "5000");
            props.put("mail.smtp.writetimeout", "5000");

            MimeMessage msg = dynamicSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(msg, true, "UTF-8");
            helper.setFrom(smtpUser);
            helper.setTo(to.trim());
            helper.setSubject(subject);
            helper.setText(htmlBody, true);
            dynamicSender.send(msg);
            return new EmailDeliveryResult(true, to.trim(), "");
        } catch (Exception ex) {
            log.warn("Failed to send email alert to {}: {}", to, ex.getMessage());
            String msg = ex.getMessage() == null ? "SMTP error" : ex.getMessage();
            if (msg.contains("timed out") || msg.contains("Couldn't connect")) {
                msg = "SMTP port 587 timed out (Render Free blocks SMTP — use a free Resend API key above for cloud email).";
            } else if (msg.contains("535") || msg.contains("Username and Password not accepted")) {
                msg = "Gmail rejected login (535). Use a 16-character Google App Password (myaccount.google.com/apppasswords).";
            }
            return new EmailDeliveryResult(false, to.trim(), msg);
        }
    }

    private String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a.trim();
        if (b != null && !b.isBlank()) return b.trim();
        return null;
    }

    private String resolveAlertEmail(RadarSettings settings) {
        if (settings.getAlertEmail() != null && !settings.getAlertEmail().isBlank()) {
            return settings.getAlertEmail().trim();
        }
        if (settings.getGmailEmail() != null && !settings.getGmailEmail().isBlank()) {
            return settings.getGmailEmail().trim();
        }
        return mailUsername;
    }

    private String nonNull(String s) {
        return s == null ? "" : s;
    }

    private String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
