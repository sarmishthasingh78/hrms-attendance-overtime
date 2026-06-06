package com.example.demo.attendance;

import org.springframework.data.domain.Page;

import java.util.List;

public record PagedResponse<T>(
    List<T> content,
    int currentPage,
    long totalElements,
    int totalPages
) {
    public static <T> PagedResponse<T> of(Page<T> page) {
        return new PagedResponse<>(page.getContent(), page.getNumber(), page.getTotalElements(), page.getTotalPages());
    }
}
