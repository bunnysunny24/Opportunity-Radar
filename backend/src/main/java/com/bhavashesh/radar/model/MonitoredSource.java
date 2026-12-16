package com.bhavashesh.radar.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "monitored_sources")
public class MonitoredSource {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 180)
    private String companyName;

    @Column(length = 64)
    private String category = "TECH";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32, columnDefinition = "varchar(32)")
    private SourceType connectorType;

    @Column(nullable = false, length = 1024)
    private String endpointUrl;

    @Column(length = 256)
    private String boardToken;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(nullable = false)
    private Integer checkIntervalMinutes = 30;

    private Instant lastCheckedAt;

    @Column(length = 32)
    private String lastStatus = "PENDING";

    @Column(length = 500)
    private String lastError;

    private Integer jobsFoundLastRun = 0;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getCompanyName() { return companyName; }
    public void setCompanyName(String companyName) { this.companyName = companyName; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public SourceType getConnectorType() { return connectorType; }
    public void setConnectorType(SourceType connectorType) { this.connectorType = connectorType; }

    public String getEndpointUrl() { return endpointUrl; }
    public void setEndpointUrl(String endpointUrl) { this.endpointUrl = endpointUrl; }

    public String getBoardToken() { return boardToken; }
    public void setBoardToken(String boardToken) { this.boardToken = boardToken; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public Integer getCheckIntervalMinutes() { return checkIntervalMinutes; }
    public void setCheckIntervalMinutes(Integer checkIntervalMinutes) { this.checkIntervalMinutes = checkIntervalMinutes; }

    public Instant getLastCheckedAt() { return lastCheckedAt; }
    public void setLastCheckedAt(Instant lastCheckedAt) { this.lastCheckedAt = lastCheckedAt; }

    public String getLastStatus() { return lastStatus; }
    public void setLastStatus(String lastStatus) { this.lastStatus = lastStatus; }

    public String getLastError() { return lastError; }
    public void setLastError(String lastError) { this.lastError = lastError; }

    public Integer getJobsFoundLastRun() { return jobsFoundLastRun; }
    public void setJobsFoundLastRun(Integer jobsFoundLastRun) { this.jobsFoundLastRun = jobsFoundLastRun; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
