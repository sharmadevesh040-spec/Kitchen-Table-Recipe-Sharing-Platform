package com.kitchentable.web;

import org.springframework.data.domain.Page;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public record PaginationView(
        int currentPage,
        int totalPages,
        long totalItems,
        boolean hasPrevious,
        boolean hasNext,
        String previousUrl,
        String nextUrl,
        List<PageLink> pages
) {
    public record PageLink(int number, int displayNumber, boolean current, String url) {
    }

    public static PaginationView of(Page<?> page, String basePath, Map<String, ?> queryParams) {
        int current = page.getNumber();
        int total = page.getTotalPages();
        if (total <= 1) {
            return new PaginationView(current, total, page.getTotalElements(), false, false, null, null, List.of());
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
            links.add(new PageLink(i, i + 1, i == current, buildPageUrl(basePath, queryParams, i)));
        }
        int prevPage = Math.max(0, current - 1);
        int nextPage = Math.min(total - 1, current + 1);
        return new PaginationView(
                current,
                total,
                page.getTotalElements(),
                page.hasPrevious(),
                page.hasNext(),
                page.hasPrevious() ? buildPageUrl(basePath, queryParams, prevPage) : null,
                page.hasNext() ? buildPageUrl(basePath, queryParams, nextPage) : null,
                links
        );
    }

    public static PaginationView of(Page<?> page, String basePath) {
        return of(page, basePath, Collections.emptyMap());
    }

    private static String buildPageUrl(String basePath, Map<String, ?> queryParams, int pageNumber) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath(basePath);
        if (queryParams != null) {
            queryParams.forEach((key, value) -> {
                if (value != null) {
                    String text = value.toString();
                    if (!text.isBlank()) {
                        builder.queryParam(key, text);
                    }
                }
            });
        }
        builder.queryParam("page", pageNumber);
        return builder.toUriString();
    }
}
