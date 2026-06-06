package com.example.demo.attendance;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface AttendanceRepository extends JpaRepository<AttendanceLog, Long> {

    // Find open clock-in (no clock-out) for a worker
    Optional<AttendanceLog> findByWorkerIdAndClockOutIsNull(Long workerId);

    // Paginated history with JOIN FETCH to avoid N+1
    @EntityGraph(attributePaths = {"worker", "site"})
    @Query("SELECT a FROM AttendanceLog a WHERE a.worker.id = :workerId " +
           "AND a.clockIn >= :from AND a.clockIn <= :to")
    Page<AttendanceLog> findByWorkerAndDateRange(
        Long workerId, LocalDateTime from, LocalDateTime to, Pageable pageable
    );

    // Sum of overtime hours for a worker in a year-month (for 60h cap check)
    @Query("SELECT COALESCE(SUM(a.overtimeHours), 0) FROM AttendanceLog a " +
           "WHERE a.worker.id = :workerId " +
           "AND FUNCTION('YEAR', a.clockIn) = :year " +
           "AND FUNCTION('MONTH', a.clockIn) = :month " +
           "AND a.clockOut IS NOT NULL")
    Double sumOvertimeHoursForMonth(Long workerId, int year, int month);
}
