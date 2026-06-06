package com.example.demo.event;

import java.math.BigDecimal;

/**
 * TICKET LF-204: Published AFTER the settlement transaction commits.
 * Using @TransactionalEventListener(phase = AFTER_COMMIT) guarantees
 * the SMS fires only when DB changes are durable. If SMS fails, data is still correct.
 */
public record OvertimeSettledEvent(Long workerId, String workerName, String month, BigDecimal totalAmount) {}
