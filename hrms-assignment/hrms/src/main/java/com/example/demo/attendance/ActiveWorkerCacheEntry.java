package com.example.demo.attendance;

import java.io.Serializable;
import java.time.LocalDateTime;

public record ActiveWorkerCacheEntry(
    Long workerId,
    String workerName,
    Long siteId,
    String siteName,
    LocalDateTime clockIn
) implements Serializable {}
