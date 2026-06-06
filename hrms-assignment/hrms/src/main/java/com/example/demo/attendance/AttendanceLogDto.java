package com.example.demo.attendance;

import java.time.LocalDateTime;

public record AttendanceLogDto(
    Long id,
    Long workerId,
    String workerName,
    Long siteId,
    String siteName,
    LocalDateTime clockIn,
    LocalDateTime clockOut,
    Double totalHours,
    Double overtimeHours,
    boolean flagged
) {
    public static AttendanceLogDto from(AttendanceLog a) {
        return new AttendanceLogDto(
            a.getId(),
            a.getWorker().getId(),
            a.getWorker().getName(),
            a.getSite().getId(),
            a.getSite().getName(),
            a.getClockIn(),
            a.getClockOut(),
            a.getTotalHours(),
            a.getOvertimeHours(),
            a.isFlagged()
        );
    }
}
