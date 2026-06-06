package com.example.demo.attendance;

import com.example.demo.exception.BusinessRuleException;
import com.example.demo.exception.ConflictException;
import com.example.demo.exception.ResourceNotFoundException;
import com.example.demo.overtime.OvertimeEntry;
import com.example.demo.overtime.OvertimeRepository;
import com.example.demo.overtime.SettlementStatus;
import com.example.demo.site.Site;
import com.example.demo.site.SiteService;
import com.example.demo.worker.Worker;
import com.example.demo.worker.WorkerService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AttendanceService {

    private static final double STANDARD_SHIFT_HOURS = 8.0;
    private static final double OVERTIME_TIER1_LIMIT = 2.0;  // first 2h OT at 1.5x
    private static final double MONTHLY_OT_CAP = 60.0;
    private static final double FLAGGED_THRESHOLD = 16.0;

    private final AttendanceRepository attendanceRepository;
    private final OvertimeRepository overtimeRepository;
    private final WorkerService workerService;
    private final SiteService siteService;
    private final ActiveWorkerCacheService cacheService;

    @Transactional
    public AttendanceLog clockIn(Long workerId, Long siteId) {
        Worker worker = workerService.getActiveWorkerOrThrow(workerId);
        Site site = siteService.getActiveSiteOrThrow(siteId);

        // Business rule: no double clock-in
        Optional<AttendanceLog> existing = attendanceRepository.findByWorkerIdAndClockOutIsNull(workerId);
        if (existing.isPresent()) {
            String currentSite = existing.get().getSite().getName();
            throw new ConflictException("DUPLICATE_CLOCK_IN",
                "Worker is already clocked in at Site: " + currentSite);
        }

        LocalDateTime now = LocalDateTime.now();
        AttendanceLog log = AttendanceLog.builder()
            .worker(worker)
            .site(site)
            .clockIn(now)
            .build();
        AttendanceLog saved = attendanceRepository.save(log);

        cacheService.add(worker, site, now);
        return saved;
    }

    @Transactional
    public AttendanceLog clockOut(Long workerId) {
        AttendanceLog log = attendanceRepository.findByWorkerIdAndClockOutIsNull(workerId)
            .orElseThrow(() -> new BusinessRuleException("NOT_CLOCKED_IN",
                "Worker " + workerId + " is not currently clocked in"));

        LocalDateTime now = LocalDateTime.now();
        double totalHours = java.time.Duration.between(log.getClockIn(), now).toMinutes() / 60.0;

        // Flag if shift exceeds 16 hours
        boolean flagged = totalHours > FLAGGED_THRESHOLD;

        double overtimeHours = 0;
        if (totalHours > STANDARD_SHIFT_HOURS) {
            double rawOt = totalHours - STANDARD_SHIFT_HOURS;

            // Apply monthly cap of 60 hours
            int year = log.getClockIn().getYear();
            int month = log.getClockIn().getMonthValue();
            double alreadyUsedOt = attendanceRepository.sumOvertimeHoursForMonth(workerId, year, month);
            double remaining = MONTHLY_OT_CAP - alreadyUsedOt;
            overtimeHours = Math.max(0, Math.min(rawOt, remaining));
        }

        log.setClockOut(now);
        log.setTotalHours(Math.round(totalHours * 100.0) / 100.0);
        log.setOvertimeHours(overtimeHours);
        log.setFlagged(flagged);
        AttendanceLog saved = attendanceRepository.save(log);

        // Create OvertimeEntry if applicable
        if (overtimeHours > 0) {
            createOvertimeEntry(log.getWorker(), saved, overtimeHours);
        }

        cacheService.remove(workerId);
        return saved;
    }

    /**
     * Overtime rate: 1.5x daily wage for first 2h, 2x beyond that.
     * Daily wage rate is per day (8h standard). Hourly = dailyRate / 8.
     */
    private void createOvertimeEntry(Worker worker, AttendanceLog log, double overtimeHours) {
        BigDecimal hourlyBase = worker.getDailyWageRate().divide(BigDecimal.valueOf(8), 4, java.math.RoundingMode.HALF_UP);

        double tier1 = Math.min(overtimeHours, OVERTIME_TIER1_LIMIT);
        double tier2 = Math.max(0, overtimeHours - OVERTIME_TIER1_LIMIT);

        BigDecimal tier1Amount = hourlyBase.multiply(BigDecimal.valueOf(1.5)).multiply(BigDecimal.valueOf(tier1));
        BigDecimal tier2Amount = hourlyBase.multiply(BigDecimal.valueOf(2.0)).multiply(BigDecimal.valueOf(tier2));
        BigDecimal totalAmount = tier1Amount.add(tier2Amount).setScale(2, java.math.RoundingMode.HALF_UP);

        // Effective blended rate for record-keeping
        BigDecimal effectiveRate = overtimeHours > 0
            ? totalAmount.divide(BigDecimal.valueOf(overtimeHours), 4, java.math.RoundingMode.HALF_UP)
            : BigDecimal.ZERO;

        OvertimeEntry entry = OvertimeEntry.builder()
            .worker(worker)
            .attendance(log)
            .date(log.getClockIn().toLocalDate())
            .overtimeHours(overtimeHours)
            .overtimeRate(effectiveRate)
            .amount(totalAmount)
            .settlementStatus(SettlementStatus.PENDING)
            .build();
        overtimeRepository.save(entry);
    }

    /**
     * Active workers — served from Redis exclusively.
     * If Redis is down, returns empty list (cache service handles graceful fallback).
     */
    public java.util.List<ActiveWorkerCacheEntry> getActiveWorkers() {
        return cacheService.getAllActive();
    }

    public PagedResponse<AttendanceLogDto> getAttendanceLog(
            Long workerId, LocalDateTime from, LocalDateTime to, Pageable pageable) {
        Page<AttendanceLog> page = attendanceRepository.findByWorkerAndDateRange(workerId, from, to, pageable);
        return PagedResponse.of(page.map(AttendanceLogDto::from));
    }
}
