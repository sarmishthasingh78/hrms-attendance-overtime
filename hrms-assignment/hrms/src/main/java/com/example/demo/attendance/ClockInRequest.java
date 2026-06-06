package com.example.demo.attendance;

import jakarta.validation.constraints.NotNull;

public record ClockInRequest(@NotNull Long workerId, @NotNull Long siteId) {}
