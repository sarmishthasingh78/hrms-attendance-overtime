package com.example.demo.overtime;

import java.math.BigDecimal;

public record SettlementResult(
    Long workerId,
    String month,
    int entriesSettled,
    BigDecimal totalAmount
) {}
