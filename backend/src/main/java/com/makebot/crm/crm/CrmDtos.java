package com.makebot.crm.crm;

import jakarta.validation.constraints.*;
import java.time.*;
import java.util.List;

public final class CrmDtos {
    private CrmDtos(){}
    public enum Stage { NEW_INQUIRY, CONTACTED, DEMO_SCHEDULED, PROPOSAL_SENT, ENROLLED_PARTNERED, LOST_DROPPED }
    public enum Source { WEBSITE, REFERRAL, SCHOOL_EVENT, WALK_IN, PARTNER, OTHER }
    public enum Priority { LOW, MEDIUM, HIGH }
    public enum TaskStatus { OPEN, COMPLETED, CANCELLED }
    public enum ActivityType { NOTE, CALL_LOG, MEETING, STATUS_CHANGE }
    public record ActivityRequest(@NotNull ActivityType activityType, @NotBlank @Size(max=255) String summary,
                                  @Size(max=4000) String details, Instant occurredAt) {}
    public record TaskCreateRequest(Long contactId, @NotNull Long assignedTo, @NotBlank @Size(max=200) String title,
                                    @Size(max=1000) String description, @NotNull LocalDate dueDate, Priority priority) {}
    public record TaskPatchRequest(Long assignedTo, LocalDate dueDate, TaskStatus status, Long version) {}
    public record TagCreateRequest(@NotBlank @Size(max=100) String name) {}
    public record PipelineRequest(@NotNull Long version, Stage stage, @Size(max=255) String lostReason,
                                  Source leadSource, Priority priority, Long assignedToUserId, List<@NotNull Long> tagIds) {}
    public record BulkRequest(@NotEmpty @Size(max=50000) List<@NotNull Long> ids,
                              Long assignedToUserId, Long tagId, Stage stage, @Size(max=255) String lostReason) {}
}
