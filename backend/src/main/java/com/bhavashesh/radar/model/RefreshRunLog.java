package com.bhavashesh.radar.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "refresh_run_logs")
public class RefreshRunLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 32)
    private String triggerType;

    @Column(nullable = false)
    private Instant startedAt = Instant.now();

    private Instant finishedAt;

    private int sourcesChecked;
    private int newJobsFound;
    private int duplicatesSkipped;
    private int emailsParsed;

    @Column(length = 32)
    private String status = "RUNNING";

    @Column(length = 600)
    private String summary;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTriggerType() { return triggerType; }
    public void setTriggerType(String triggerType) { this.triggerType = triggerType; }

    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }

    public Instant getFinishedAt() { return finishedAt; }
    public void setFinishedAt(Instant finishedAt) { this.finishedAt = finishedAt; }

    public int getSourcesChecked() { return sourcesChecked; }
    public void setSourcesChecked(int sourcesChecked) { this.sourcesChecked = sourcesChecked; }

    public int getNewJobsFound() { return newJobsFound; }
    public void setNewJobsFound(int newJobsFound) { this.newJobsFound = newJobsFound; }

    public int getDuplicatesSkipped() { return duplicatesSkipped; }
    public void setDuplicatesSkipped(int duplicatesSkipped) { this.duplicatesSkipped = duplicatesSkipped; }

    public int getEmailsParsed() { return emailsParsed; }
    public void setEmailsParsed(int emailsParsed) { this.emailsParsed = emailsParsed; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
}
