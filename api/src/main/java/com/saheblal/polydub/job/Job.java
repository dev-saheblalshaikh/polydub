package com.saheblal.polydub.job;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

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
    private String workerJobId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false)
    private JobStatus status;

    @Column(length = 2000)
    private String error;

    @Column(nullable = false)
    private Instant createdAt;
    
    @Column(nullable = false)
    private Instant updatedAt;

    protected Job() {
    }

    public Job(UUID id, String sourceUrl, String languages, Integer numSpeakers) {
        this.id = id;
        this.sourceUrl = sourceUrl;
        this.languages = languages;
        this.numSpeakers = numSpeakers;
        this.status = JobStatus.QUEUED;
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

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
