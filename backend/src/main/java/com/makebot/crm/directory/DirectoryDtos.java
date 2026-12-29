package com.makebot.crm.directory;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class DirectoryDtos {
    private DirectoryDtos() {}
    public record IdRequest(Map<String, Object> filters, List<Long> excludeIds) {}
    public record IdResponse(long count, List<Long> ids) {}
    public record LookupItem(Long id, String name, String city,@com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL) String franchiseCode) {}
    public record Item(Long id, String type, String name, String email, String phone, String city) {}
    public record SearchResponse(List<Item> students, List<Item> schools, List<Item> mentors, List<Item> centres,List<Item> franchisees) {}
    public record Recent(Long id, String type, String name, Instant createdAt) {}
    public record DashboardSummary(Map<String, Long> totals, Map<String, Long> archived,
                                   List<Recent> recent, EmailStats emailStats) {}
    public record EmailStats(long campaigns, long sent, long failed) {}
}
