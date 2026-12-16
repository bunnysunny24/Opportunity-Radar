package com.bhavashesh.radar.controller;

import com.bhavashesh.radar.model.RadarSettings;
import com.bhavashesh.radar.repository.RadarSettingsRepository;
import com.bhavashesh.radar.service.GmailIntegrationService;
import com.bhavashesh.radar.service.NotificationService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/settings")
public class SettingsController {

    private final RadarSettingsRepository settingsRepo;
    private final NotificationService notificationService;
    private final GmailIntegrationService gmailService;

    public SettingsController(
            RadarSettingsRepository settingsRepo,
            NotificationService notificationService,
            GmailIntegrationService gmailService) {
        this.settingsRepo = settingsRepo;
        this.notificationService = notificationService;
        this.gmailService = gmailService;
    }

    @GetMapping
    public RadarSettings get() {
        return settingsRepo.findById(1L).orElseGet(RadarSettings::new);
    }

    @PutMapping
    public RadarSettings update(@RequestBody RadarSettings updated) {
        RadarSettings existing = settingsRepo.findById(1L).orElseGet(RadarSettings::new);
        updated.setId(1L);
        if (updated.getGmailAppPassword() == null || updated.getGmailAppPassword().isBlank()) {
            updated.setGmailAppPassword(existing.getGmailAppPassword());
        }
        if (updated.getResendApiKey() == null || updated.getResendApiKey().isBlank()) {
            updated.setResendApiKey(existing.getResendApiKey());
        }
        updated.setVapidPublicKey(existing.getVapidPublicKey());
        updated.setVapidPrivateKey(existing.getVapidPrivateKey());
        return settingsRepo.save(updated);
    }

    public record TestEmailRequest(String email, String gmailEmail, String gmailAppPassword, String resendApiKey) {}

    @PostMapping("/test-email")
    public NotificationService.EmailDeliveryResult testEmail(@RequestBody TestEmailRequest req) {
        RadarSettings settings = get();
        if (req.gmailEmail() != null && !req.gmailEmail().isBlank()) {
            settings.setGmailEmail(req.gmailEmail().trim());
        }
        if (req.gmailAppPassword() != null && !req.gmailAppPassword().isBlank()) {
            settings.setGmailAppPassword(req.gmailAppPassword().trim());
        }
        if (req.resendApiKey() != null && !req.resendApiKey().isBlank()) {
            settings.setResendApiKey(req.resendApiKey().trim());
        }
        String target = (req.email() != null && !req.email().isBlank()) ? req.email() : settings.getAlertEmail();
        return notificationService.sendTestEmailDetailed(target, settings);
    }

    public record TestNtfyRequest(String serverUrl, String topic) {}

    @PostMapping("/test-ntfy")
    public Map<String, Object> testNtfy(@RequestBody TestNtfyRequest req) {
        RadarSettings settings = get();
        String server = (req.serverUrl() != null && !req.serverUrl().isBlank())
                ? req.serverUrl().trim() : settings.getNtfyServerUrl();
        String topic = (req.topic() != null && !req.topic().isBlank())
                ? req.topic().trim() : settings.getNtfyTopic();
        boolean sent = notificationService.sendTestNtfy(server, topic);
        return Map.of("sent", sent, "topic", topic == null ? "" : topic);
    }

    public record TestTelegramRequest(String chatId, String botToken) {}

    @PostMapping("/test-telegram")
    public Map<String, Object> testTelegram(@RequestBody TestTelegramRequest req) {
        RadarSettings settings = get();
        String chatId = (req.chatId() != null && !req.chatId().isBlank())
                ? req.chatId().trim() : settings.getTelegramChatId();
        boolean sent = notificationService.sendTestTelegram(chatId, req.botToken());
        return Map.of("sent", sent, "chatId", chatId == null ? "" : chatId);
    }

    public record GmailSyncRequest(String appPassword) {}

    @PostMapping("/sync-gmail")
    public GmailIntegrationService.GmailSyncResult syncGmail(@RequestBody(required = false) GmailSyncRequest req) {
        RadarSettings settings = get();
        String pwd = req != null ? req.appPassword() : null;
        return gmailService.syncRecentEmails(settings, pwd);
    }
}
