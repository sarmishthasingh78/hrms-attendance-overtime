package com.example.demo.overtime;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record OvertimeSummaryDto(
    Long workerId,
    String month,
    double totalOvertimeHours,
    BigDecimal totalPayoutAmount,
    SettlementStatus overallStatus,
    List<OvertimeEntryDto> breakdown
) {
    public record OvertimeEntryDto(
        LocalDate date,
        double overtimeHours,
        BigDecimal amount,
        SettlementStatus status
    ) {}
}
