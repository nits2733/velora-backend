package com.velora.backend.repository.workforce;

import com.velora.backend.entity.workforce.Worker;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkerRepository extends JpaRepository<Worker, Long> {
    Page<Worker> findByActiveTrue(Pageable pageable);
}
