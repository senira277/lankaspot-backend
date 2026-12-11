package com.lankaspot.server.scheduler.repository;

import com.lankaspot.server.scheduler.model.Scheduler;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SchedulerRepository extends JpaRepository<Scheduler, Long> {

    Optional<Scheduler> findBySchedulerName(String schedulerName);
}