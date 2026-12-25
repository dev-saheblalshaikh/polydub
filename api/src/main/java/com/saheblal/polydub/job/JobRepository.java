package com.saheblal.polydub.job;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface JobRepository extends JpaRepository<Job, UUID> {

    List<Job> findByStatusOrderByCreatedAtAsc(JobStatus status);
}
