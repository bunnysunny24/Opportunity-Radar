package com.bhavashesh.radar.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "tracked_applications")
public class TrackedApplication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long jobOpportunityId;

    @Column(nullable = false, length = 180)
    private String company;

    @Column(nullable = false, length = 300)
    private String roleTitle;

    @Column(length = 200)
    private String location;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ApplicationStatus status = ApplicationStatus.APPLIED;

    @Column(length = 120)
    private String source;

    @Column(length = 1024)
    private String applyUrl;

    private Instant appliedAt;

    private Instant lastEmailAt;

    @Column(length = 600)
    private String lastUpdateNote;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getJobOpportunityId() { return jobOpportunityId; }
    public void setJobOpportunityId(Long jobOpportunityId) { this.jobOpportunityId = jobOpportunityId; }

    public String getCompany() { return company; }
    public void setCompany(String company) { this.company = company; }

    public String getRoleTitle() { return roleTitle; }
    public void setRoleTitle(String roleTitle) { this.roleTitle = roleTitle; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }

    public ApplicationStatus getStatus() { return status; }
    public void setStatus(ApplicationStatus status) { this.status = status; }

    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }

    public String getApplyUrl() { return applyUrl; }
    public void setApplyUrl(String applyUrl) { this.applyUrl = applyUrl; }

    public Instant getAppliedAt() { return appliedAt; }
    public void setAppliedAt(Instant appliedAt) { this.appliedAt = appliedAt; }

    public Instant getLastEmailAt() { return lastEmailAt; }
    public void setLastEmailAt(Instant lastEmailAt) { this.lastEmailAt = lastEmailAt; }

    public String getLastUpdateNote() { return lastUpdateNote; }
    public void setLastUpdateNote(String lastUpdateNote) { this.lastUpdateNote = lastUpdateNote; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
