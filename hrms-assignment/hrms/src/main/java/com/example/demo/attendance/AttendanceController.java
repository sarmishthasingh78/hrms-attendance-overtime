package com.example.demo.attendance;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("api/attendance")
@RequiredArgsConstructor
public class AttendanceController {

    private final AttendanceService attendanceService;

    @PostMapping("clock-in")
    public ResponseEntity<AttendanceLogDto> clockIn(@Valid @RequestBody ClockInRequest req) {
        AttendanceLog log = attendanceService.clockIn(req.workerId(), req.siteId());
        return ResponseEntity.ok(AttendanceLogDto.from(log));
    }

    @PostMapping("clock-out")
    public ResponseEntity<AttendanceLogDto> clockOut(@Valid @RequestBody ClockOutRequest req) {
        AttendanceLog log = attendanceService.clockOut(req.workerId());
        return ResponseEntity.ok(AttendanceLogDto.from(log));
    }

    /** Served exclusively from Redis cache */
    @GetMapping("active")
    public ResponseEntity<List<ActiveWorkerCacheEntry>> getActive() {
        return ResponseEntity.ok(attendanceService.getActiveWorkers());
    }

    @GetMapping("log")
    public ResponseEntity<PagedResponse<AttendanceLogDto>> getLog(
            @RequestParam Long workerId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(attendanceService.getAttendanceLog(workerId, from, to, pageable));
    }
}
