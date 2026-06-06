package com.example.demo.overtime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface OvertimeRepository extends JpaRepository<OvertimeEntry, Long> {

    @Query("SELECT o FROM OvertimeEntry o WHERE o.worker.id = :workerId " +
           "AND FUNCTION('YEAR', o.date) = :year " +
           "AND FUNCTION('MONTH', o.date) = :month")
    List<OvertimeEntry> findByWorkerAndMonth(Long workerId, int year, int month);

    @Query("SELECT COALESCE(SUM(o.overtimeHours), 0) FROM OvertimeEntry o " +
           "WHERE o.worker.id = :workerId " +
           "AND FUNCTION('YEAR', o.date) = :year " +
           "AND FUNCTION('MONTH', o.date) = :month")
    Double sumOvertimeHoursForMonth(Long workerId, int year, int month);
}
