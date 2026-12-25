package com.saheblal.polydub.job;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "jobs")
public class Job {
    @Id @JdbcTypeCode(SqlTypes.BINARY) private UUID id;
    @Column(nullable = false) private String sourceUrl;
    @Column(nullable = false) private String languages;
    private Integer numSpeakers;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR) @Column(nullable = false) private JobStatus status;
    @Column(length = 2000) private String error;
    @Column(nullable = false) private Instant createdAt;
    @Column(nullable = false) private Instant updatedAt;

    protected Job() {}
    public Job(UUID id, String sourceUrl, String languages, Integer numSpeakers) {
        this.id = id; this.sourceUrl = sourceUrl; this.languages = languages; this.numSpeakers = numSpeakers;
        this.status = JobStatus.QUEUED; this.createdAt = Instant.now(); this.updatedAt = this.createdAt;
    }
    @PreUpdate void touch() { updatedAt = Instant.now(); }
    public UUID getId() { return id; }
    public String getSourceUrl() { return sourceUrl; }
    public String getLanguages() { return languages; }
    public Integer getNumSpeakers() { return numSpeakers; }
    public JobStatus getStatus() { return status; }
    public String getError() { return error; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
