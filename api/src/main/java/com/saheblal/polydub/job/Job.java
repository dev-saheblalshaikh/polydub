package com.saheblal.polydub.job;

import com.saheblal.polydub.auth.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "jobs")
public class Job {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    private UUID id;

    @Column(nullable = false)
    private String sourceUrl;

    @Column(nullable = false)
    private String languages;

    private Integer numSpeakers;
    private Integer startSeconds;
    private Integer endSeconds;
    @ManyToOne private User user;
    private String workerJobId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false)
    private JobStatus status;

    @Column(length = 2000)
    private String error;

    @Column(nullable = false)
    private Integer progress;

    @Column(nullable = false, length = 32)
    private String stage;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    private Instant finishedAt;

    protected Job() {}

    public Job(UUID id, String sourceUrl, String languages, Integer numSpeakers) {
        this(id, sourceUrl, languages, numSpeakers, null, null);
    }

    public Job(
            UUID id,
            String sourceUrl,
            String languages,
            Integer numSpeakers,
            Integer startSeconds,
            Integer endSeconds) {
        this.id = id;
        this.sourceUrl = sourceUrl;
        this.languages = languages;
        this.numSpeakers = numSpeakers;
        this.startSeconds = startSeconds;
        this.endSeconds = endSeconds;
        this.status = JobStatus.QUEUED;
        this.progress = 0;
        this.stage = "queued";
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public String getLanguages() {
        return languages;
    }

    public Integer getNumSpeakers() {
        return numSpeakers;
    }

    public Integer getStartSeconds() {
        return startSeconds;
    }

    public Integer getEndSeconds() {
        return endSeconds;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public String getWorkerJobId() {
        return workerJobId;
    }

    public void setWorkerJobId(String workerJobId) {
        this.workerJobId = workerJobId;
    }

    public void setStatus(JobStatus status) {
        this.status = status;
    }

    public void setError(String error) {
        this.error = error;
    }

    public JobStatus getStatus() {
        return status;
    }

    public String getError() {
        return error;
    }

    public Integer getProgress() {
        return progress;
    }

    public String getStage() {
        return stage;
    }

    public void setProgress(Integer progress) {
        if (progress != null) this.progress = progress;
    }

    public void setStage(String stage) {
        if (stage != null && !stage.isBlank()) this.stage = stage;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public void setFinishedAt(Instant finishedAt) {
        if (this.finishedAt == null) this.finishedAt = finishedAt;
    }
}
