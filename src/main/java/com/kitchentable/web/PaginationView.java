package com.kitchentable.web;

import org.springframework.data.domain.Page;

import java.util.ArrayList;
import java.util.List;

public record PaginationView(
        int currentPage,
        int totalPages,
        long totalItems,
        boolean hasPrevious,
        boolean hasNext,
        int previousPage,
        int nextPage,
        List<PageLink> pages
) {
    public record PageLink(int number, int displayNumber, boolean current) {
    }

    public static PaginationView of(Page<?> page) {
        int current = page.getNumber();
        int total = page.getTotalPages();
        if (total <= 1) {
            return new PaginationView(current, total, page.getTotalElements(), false, false, 0, 0, List.of());
        }
        int start = Math.max(0, current - 2);
        int end = Math.min(total - 1, current + 2);
        if (end - start < 4) {
            if (start == 0) {
                end = Math.min(total - 1, 4);
            } else if (end == total - 1) {
                start = Math.max(0, total - 5);
            }
        }
        List<PageLink> links = new ArrayList<>();
        for (int i = start; i <= end; i++) {
            links.add(new PageLink(i, i + 1, i == current));
        }
        return new PaginationView(
                current,
                total,
                page.getTotalElements(),
                page.hasPrevious(),
                page.hasNext(),
                Math.max(0, current - 1),
                Math.min(total - 1, current + 1),
                links
        );
    }
}
