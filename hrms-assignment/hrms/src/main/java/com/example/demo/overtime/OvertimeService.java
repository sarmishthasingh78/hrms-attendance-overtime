package com.example.demo.overtime;

import com.example.demo.event.OvertimeSettledEvent;
import com.example.demo.exception.BusinessRuleException;
import com.example.demo.exception.ConflictException;
import com.example.demo.worker.Worker;
import com.example.demo.worker.WorkerService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OvertimeService {

    private final OvertimeRepository overtimeRepository;
    private final WorkerService workerService;
    private final ApplicationEventPublisher eventPublisher;

    public OvertimeSummaryDto getSummary(Long workerId, int year, int month) {
        // External API call (e.g. minimum wage rates) goes HERE — before any @Transactional work.
        // This avoids holding a DB connection open while waiting on a network call (LF-205).
        // BigDecimal govtMinWage = externalWageApiClient.fetchMinWage(year, month); // example

        List<OvertimeEntry> entries = overtimeRepository.findByWorkerAndMonth(workerId, year, month);
        String monthStr = String.format("%d-%02d", year, month);

        double totalHours = entries.stream().mapToDouble(OvertimeEntry::getOvertimeHours).sum();
        BigDecimal totalPayout = entries.stream()
            .map(OvertimeEntry::getAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        SettlementStatus overall = entries.isEmpty() ? SettlementStatus.PENDING :
            entries.stream().allMatch(e -> e.getSettlementStatus() == SettlementStatus.SETTLED)
                ? SettlementStatus.SETTLED : SettlementStatus.PENDING;

        List<OvertimeSummaryDto.OvertimeEntryDto> breakdown = entries.stream()
            .map(e -> new OvertimeSummaryDto.OvertimeEntryDto(
                e.getDate(), e.getOvertimeHours(), e.getAmount(), e.getSettlementStatus()))
            .toList();

        return new OvertimeSummaryDto(workerId, monthStr, totalHours, totalPayout, overall, breakdown);
    }

    /**
     * TICKET LF-204: The entire settlement for a worker+month is one atomic @Transactional.
     * The SMS fires AFTER_COMMIT via ApplicationEventPublisher — never during the transaction.
     *
     * Spring proxy trap avoided: this method is called from the controller (external call),
     * so the @Transactional proxy is correctly applied.
     */
    @Transactional
    public SettlementResult settle(Long workerId, String monthStr) {
        // Parse month
        String[] parts = monthStr.split("-");
        int year = Integer.parseInt(parts[0]);
        int month = Integer.parseInt(parts[1]);

        // Business rule: cannot settle current or future month
        LocalDate now = LocalDate.now();
        LocalDate targetMonth = LocalDate.of(year, month, 1);
        if (!targetMonth.isBefore(LocalDate.of(now.getYear(), now.getMonth(), 1))) {
            throw new BusinessRuleException("INVALID_SETTLEMENT_MONTH",
                "Cannot settle current or future month. Only completed months can be settled.");
        }

        List<OvertimeEntry> entries = overtimeRepository.findByWorkerAndMonth(workerId, year, month);

        if (entries.isEmpty()) {
            throw new BusinessRuleException("NO_OVERTIME_ENTRIES",
                "No overtime entries found for worker " + workerId + " in " + monthStr);
        }

        // Check if already fully settled
        boolean allSettled = entries.stream().allMatch(e -> e.getSettlementStatus() == SettlementStatus.SETTLED);
        if (allSettled) {
            throw new ConflictException("ALREADY_SETTLED",
                "Overtime for worker " + workerId + " in " + monthStr + " is already settled.");
        }

        // Settle all in one transaction — all or nothing
        BigDecimal total = BigDecimal.ZERO;
        for (OvertimeEntry entry : entries) {
            if (entry.getSettlementStatus() == SettlementStatus.SETTLED) {
                throw new ConflictException("PARTIALLY_SETTLED",
                    "Entry " + entry.getId() + " is already settled. Re-run on clean data.");
            }
            entry.setSettlementStatus(SettlementStatus.SETTLED);
            total = total.add(entry.getAmount());
        }
        overtimeRepository.saveAll(entries);

        Worker worker = workerService.getActiveWorkerOrThrow(workerId);
        // Publish event — listener fires AFTER_COMMIT (see OvertimeSettledEventListener)
        eventPublisher.publishEvent(new OvertimeSettledEvent(workerId, worker.getName(), monthStr, total));

        return new SettlementResult(workerId, monthStr, entries.size(), total);
    }
}
