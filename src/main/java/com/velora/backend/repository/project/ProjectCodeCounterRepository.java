package com.velora.backend.repository.project;

import com.velora.backend.entity.project.ProjectCodeCounter;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

public interface ProjectCodeCounterRepository extends JpaRepository<ProjectCodeCounter, Short> {

    /** Serialises code issuing: the second caller waits for the first transaction to finish. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ProjectCodeCounter> findWithLockById(Short id);
}
