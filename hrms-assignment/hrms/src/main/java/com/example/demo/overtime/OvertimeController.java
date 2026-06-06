package com.example.demo.overtime;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("api/overtime")
@RequiredArgsConstructor
public class OvertimeController {

    private final OvertimeService overtimeService;

    @GetMapping("summary/{workerId}")
    public ResponseEntity<OvertimeSummaryDto> getSummary(
            @PathVariable Long workerId,
            @RequestParam String month) {
        String[] parts = month.split("-");
        return ResponseEntity.ok(overtimeService.getSummary(workerId,
            Integer.parseInt(parts[0]), Integer.parseInt(parts[1])));
    }

    @PostMapping("settle/{workerId}")
    public ResponseEntity<SettlementResult> settle(
            @PathVariable Long workerId,
            @RequestParam String month) {
        return ResponseEntity.ok(overtimeService.settle(workerId, month));
    }
}
