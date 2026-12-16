package com.bhavashesh.radar.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "job_opportunities", indexes = {
    @Index(name = "idx_job_dedup_key", columnList = "dedupKey", unique = true),
    @Index(name = "idx_job_discovered_at", columnList = "discoveredAt"),
    @Index(name = "idx_job_status", columnList = "status")
})
public class JobOpportunity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 128)
    private String dedupKey;

    @Column(length = 256)
    private String externalId;

    @Column(nullable = false, length = 180)
    private String company;

    @Column(length = 512)
    private String companyLogoUrl;

    @Column(nullable = false, length = 600)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private JobType jobType = JobType.FULL_TIME;

    @Column(length = 1000)
    private String location;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private WorkMode workMode = WorkMode.UNKNOWN;

    @Column(length = 180)
    private String salary;

    @Column(length = 400)
    private String eligibility;

    @Column(length = 600)
    private String skills;

    @Column(columnDefinition = "TEXT")
    private String descriptionSnippet;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32, columnDefinition = "varchar(32)")
    private SourceType sourceType = SourceType.CAREER_PAGE;

    @Column(nullable = false, length = 180)
    private String sourceName;

    @Column(nullable = false, length = 1024)
    private String applyUrl;

    private Instant postedAt;

    @Column(nullable = false)
    private Instant discoveredAt = Instant.now();

    @Column(nullable = false)
    private Instant lastSeenAt = Instant.now();

    private Instant deadline;

    @Column(nullable = false)
    private Integer matchScore = 0;

    @Column(length = 600)
    private String matchReasons;

    @Column(nullable = false)
    private boolean relevantForUser = true;

    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean batch2027Eligible = true;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private JobStatus status = JobStatus.NEW;

    @Column(nullable = false)
    private boolean notified = false;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getDedupKey() { return dedupKey; }
    public void setDedupKey(String dedupKey) { this.dedupKey = dedupKey; }

    public String getExternalId() { return externalId; }
    public void setExternalId(String externalId) { this.externalId = externalId; }

    public String getCompany() { return company; }
    public void setCompany(String company) { this.company = company; }

    public String getCompanyLogoUrl() { return companyLogoUrl; }
    public void setCompanyLogoUrl(String companyLogoUrl) { this.companyLogoUrl = companyLogoUrl; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public JobType getJobType() { return jobType; }
    public void setJobType(JobType jobType) { this.jobType = jobType; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }

    public WorkMode getWorkMode() { return workMode; }
    public void setWorkMode(WorkMode workMode) { this.workMode = workMode; }

    public String getSalary() { return salary; }
    public void setSalary(String salary) { this.salary = salary; }

    public String getEligibility() { return eligibility; }
    public void setEligibility(String eligibility) { this.eligibility = eligibility; }

    public String getSkills() { return skills; }
    public void setSkills(String skills) { this.skills = skills; }

    public String getDescriptionSnippet() { return descriptionSnippet; }
    public void setDescriptionSnippet(String descriptionSnippet) { this.descriptionSnippet = descriptionSnippet; }

    public SourceType getSourceType() { return sourceType; }
    public void setSourceType(SourceType sourceType) { this.sourceType = sourceType; }

    public String getSourceName() { return sourceName; }
    public void setSourceName(String sourceName) { this.sourceName = sourceName; }

    public String getApplyUrl() { return applyUrl; }
    public void setApplyUrl(String applyUrl) { this.applyUrl = applyUrl; }

    public Instant getPostedAt() { return postedAt; }
    public void setPostedAt(Instant postedAt) { this.postedAt = postedAt; }

    public Instant getDiscoveredAt() { return discoveredAt; }
    public void setDiscoveredAt(Instant discoveredAt) { this.discoveredAt = discoveredAt; }

    public Instant getLastSeenAt() { return lastSeenAt; }
    public void setLastSeenAt(Instant lastSeenAt) { this.lastSeenAt = lastSeenAt; }

    public Instant getDeadline() { return deadline; }
    public void setDeadline(Instant deadline) { this.deadline = deadline; }

    public Integer getMatchScore() { return matchScore; }
    public void setMatchScore(Integer matchScore) { this.matchScore = matchScore; }

    public String getMatchReasons() { return matchReasons; }
    public void setMatchReasons(String matchReasons) { this.matchReasons = matchReasons; }

    public boolean isRelevantForUser() { return relevantForUser; }
    public void setRelevantForUser(boolean relevantForUser) { this.relevantForUser = relevantForUser; }

    public boolean isBatch2027Eligible() { return batch2027Eligible; }
    public void setBatch2027Eligible(boolean batch2027Eligible) { this.batch2027Eligible = batch2027Eligible; }

    public JobStatus getStatus() { return status; }
    public void setStatus(JobStatus status) { this.status = status; }

    public boolean isNotified() { return notified; }
    public void setNotified(boolean notified) { this.notified = notified; }
}
