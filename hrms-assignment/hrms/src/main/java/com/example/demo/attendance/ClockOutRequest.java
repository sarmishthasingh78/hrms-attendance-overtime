package com.example.demo.attendance;

import jakarta.validation.constraints.NotNull;

public record ClockOutRequest(@NotNull Long workerId) {}
