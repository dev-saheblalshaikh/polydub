package com.saheblal.polydub.job;

import com.saheblal.polydub.auth.User;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobRepository extends JpaRepository<Job, UUID> {

    List<Job> findByStatusOrderByCreatedAtAsc(JobStatus status);

    Optional<Job> findByIdAndUser(UUID id, User user);

    Page<Job> findByUser(User user, Pageable pageable);

    List<Job> findByUserIsNull();

    List<Job> findByStatusInAndFinishedAtIsNullAndWorkerJobIdIsNotNull(List<JobStatus> statuses);
}
