package com.bhavashesh.radar.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "radar_settings")
public class RadarSettings {

    @Id
    private Long id = 1L;

    @Column(nullable = false)
    private Integer targetGraduationYear = 2027;

    @Column(nullable = false)
    private Integer refreshIntervalMinutes = 30;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private FeedMode feedMode = FeedMode.ALL_NEWEST_FIRST;

    @Column(nullable = false)
    private boolean includeAllTechRoles = true;

    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean indiaOnly = true;

    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean internAnd2027Only = true;

    @Column(nullable = false)
    private boolean emailAlertsEnabled = true;

    @Column(nullable = false)
    private boolean desktopPushEnabled = true;

    @Column(nullable = false)
    private boolean dailyDigestEnabled = true;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean ntfyEnabled = false;

    @Column(length = 300)
    private String ntfyServerUrl = "https://ntfy.sh";

    @Column(length = 180)
    private String ntfyTopic = "";

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean telegramEnabled = false;

    @Column(length = 120)
    private String telegramChatId = "";

    @Column(length = 250)
    private String alertEmail = "";

    @Column(nullable = false)
    private boolean gmailImapEnabled = false;

    @Column(length = 250)
    private String gmailEmail = "";

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Column(length = 250)
    private String gmailAppPassword = "";

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Column(length = 250)
    private String resendApiKey = "";

    @JsonIgnore
    @Column(length = 256)
    private String vapidPublicKey = "";

    @JsonIgnore
    @Column(length = 256)
    private String vapidPrivateKey = "";

    @Column(length = 500)
    private String preferredLocations = "India,Bengaluru,Bangalore,Hyderabad,Chennai,Pune,Mumbai,Gurugram,Noida,Remote - India";

    @Column(length = 800)
    private String preferredRoles = "Intern,Internship,2027,SDE Intern,Software Engineer Intern,Backend Intern,Java Intern,AI/ML Intern,Data Intern,New Grad,University Graduate,Graduate Engineer Trainee,Apprentice";

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    @PrePersist
    public void touch() {
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Integer getTargetGraduationYear() { return targetGraduationYear; }
    public void setTargetGraduationYear(Integer targetGraduationYear) { this.targetGraduationYear = targetGraduationYear; }

    public Integer getRefreshIntervalMinutes() { return refreshIntervalMinutes; }
    public void setRefreshIntervalMinutes(Integer refreshIntervalMinutes) { this.refreshIntervalMinutes = refreshIntervalMinutes; }

    public FeedMode getFeedMode() { return feedMode; }
    public void setFeedMode(FeedMode feedMode) { this.feedMode = feedMode; }

    public boolean isIncludeAllTechRoles() { return includeAllTechRoles; }
    public void setIncludeAllTechRoles(boolean includeAllTechRoles) { this.includeAllTechRoles = includeAllTechRoles; }

    public boolean isIndiaOnly() { return indiaOnly; }
    public void setIndiaOnly(boolean indiaOnly) { this.indiaOnly = indiaOnly; }

    public boolean isInternAnd2027Only() { return internAnd2027Only; }
    public void setInternAnd2027Only(boolean internAnd2027Only) { this.internAnd2027Only = internAnd2027Only; }

    public boolean isEmailAlertsEnabled() { return emailAlertsEnabled; }
    public void setEmailAlertsEnabled(boolean emailAlertsEnabled) { this.emailAlertsEnabled = emailAlertsEnabled; }

    public boolean isDesktopPushEnabled() { return desktopPushEnabled; }
    public void setDesktopPushEnabled(boolean desktopPushEnabled) { this.desktopPushEnabled = desktopPushEnabled; }

    public boolean isDailyDigestEnabled() { return dailyDigestEnabled; }
    public void setDailyDigestEnabled(boolean dailyDigestEnabled) { this.dailyDigestEnabled = dailyDigestEnabled; }

    public boolean isNtfyEnabled() { return ntfyEnabled; }
    public void setNtfyEnabled(boolean ntfyEnabled) { this.ntfyEnabled = ntfyEnabled; }

    public String getNtfyServerUrl() { return ntfyServerUrl; }
    public void setNtfyServerUrl(String ntfyServerUrl) { this.ntfyServerUrl = ntfyServerUrl; }

    public String getNtfyTopic() { return ntfyTopic; }
    public void setNtfyTopic(String ntfyTopic) { this.ntfyTopic = ntfyTopic; }

    public boolean isTelegramEnabled() { return telegramEnabled; }
    public void setTelegramEnabled(boolean telegramEnabled) { this.telegramEnabled = telegramEnabled; }

    public String getTelegramChatId() { return telegramChatId; }
    public void setTelegramChatId(String telegramChatId) { this.telegramChatId = telegramChatId; }

    public String getAlertEmail() { return alertEmail; }
    public void setAlertEmail(String alertEmail) { this.alertEmail = alertEmail; }

    public boolean isGmailImapEnabled() { return gmailImapEnabled; }
    public void setGmailImapEnabled(boolean gmailImapEnabled) { this.gmailImapEnabled = gmailImapEnabled; }

    public String getGmailEmail() { return gmailEmail; }
    public void setGmailEmail(String gmailEmail) { this.gmailEmail = gmailEmail; }

    public String getGmailAppPassword() { return gmailAppPassword; }
    public void setGmailAppPassword(String gmailAppPassword) { this.gmailAppPassword = gmailAppPassword; }

    public boolean isHasGmailAppPassword() {
        return gmailAppPassword != null && !gmailAppPassword.isBlank();
    }

    public String getResendApiKey() { return resendApiKey; }
    public void setResendApiKey(String resendApiKey) { this.resendApiKey = resendApiKey; }

    public boolean isHasResendApiKey() {
        return resendApiKey != null && !resendApiKey.isBlank();
    }

    public String getVapidPublicKey() { return vapidPublicKey; }
    public void setVapidPublicKey(String vapidPublicKey) { this.vapidPublicKey = vapidPublicKey; }

    public String getVapidPrivateKey() { return vapidPrivateKey; }
    public void setVapidPrivateKey(String vapidPrivateKey) { this.vapidPrivateKey = vapidPrivateKey; }

    public String getPreferredLocations() { return preferredLocations; }
    public void setPreferredLocations(String preferredLocations) { this.preferredLocations = preferredLocations; }

    public String getPreferredRoles() { return preferredRoles; }
    public void setPreferredRoles(String preferredRoles) { this.preferredRoles = preferredRoles; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
