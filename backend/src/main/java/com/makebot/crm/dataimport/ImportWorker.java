package com.makebot.crm.dataimport;

import com.makebot.crm.audit.AuditService;
import com.makebot.crm.common.exception.BusinessRuleException;
import com.makebot.crm.common.exception.DuplicateException;
import com.makebot.crm.common.exception.ResourceNotFoundException;
import com.makebot.crm.user.Role;
import com.makebot.crm.user.UserRepository;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
class ImportWorker {
    record Queued(long id) {}
    private static final Logger LOG = LoggerFactory.getLogger(ImportWorker.class);
    private final ImportStaging staging;
    private final ImportRecords records;
    private final UserRepository users;
    private final AuditService audit;
    private final TransactionTemplate transaction;
    private final TaskExecutor executor;

    ImportWorker(ImportStaging staging, ImportRecords records, UserRepository users, AuditService audit,
                 TransactionTemplate transaction, @Qualifier("applicationTaskExecutor") TaskExecutor executor) {
        this.staging = staging;
        this.records = records;
        this.users = users;
        this.audit = audit;
        this.transaction = transaction;
        this.executor = executor;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void recover() {
        staging.jdbc().queryForList("""
                select id from import_jobs where status in ('QUEUED','RUNNING') order by id
                """, Long.class)
                .forEach(this::submit);
    }

    @TransactionalEventListener
    public void queued(Queued event) { submit(event.id()); }

    private void submit(long id) {
        executor.execute(() -> {
            for (int row = 0; row < 100; row++) if (!process(id)) return;
            submit(id);
        });
    }

    private boolean process(long id) {
        final int[] rowNumber = {0};
        try {
            return Boolean.TRUE.equals(transaction.execute(status -> {
                var job = staging.job(id, true);
                if (!Set.of("QUEUED", "RUNNING").contains(job.status())) return false;
                var owner = users.findById(job.owner()).orElseThrow();
                var actor = UsernamePasswordAuthenticationToken.authenticated(owner.getEmail(), null, List.of());
                var row = staging.next(id);
                if (!owner.isEnabled() || owner.getRole() == Role.VIEWER) {
                    staging.jdbc().update("""
                            update import_rows set status='ERROR', messages='["Import owner no longer has permission"]'
                            where job_id=? and status in ('VALID','WARNING')
                            """, id);
                    finish(job, actor, "FAILED");
                    return false;
                }
                if (row == null) {
                    finish(job, actor, "COMPLETE");
                    return false;
                }
                if ("QUEUED".equals(job.status())) staging.jdbc().update("update import_jobs set status='RUNNING' where id=?", id);
                rowNumber[0] = row.rowNumber();
                records.create(job.type(), ImportStaging.fields(job, row), job.createMissing(), actor);
                staging.changeRow(id, row.rowNumber(), "CREATED", row.messages());
                return true;
            }));
        } catch (RuntimeException ex) {
            if (rowNumber[0] == 0) throw ex;
            String outcome = "ERROR";
            String message;
            if (ex instanceof DuplicateException) {
                outcome = "DUPLICATE";
                message = "An active matching record already exists";
            } else if (ex instanceof BusinessRuleException || ex instanceof ResourceNotFoundException || ex instanceof IllegalArgumentException) {
                message = ex.getMessage();
            } else {
                LOG.error("Import row failed: job {}, row {}", id, rowNumber[0], ex);
                message = "The record could not be saved";
            }
            staging.jdbc().update("""
                    update import_rows set status=?, messages=messages || cast(? as jsonb)
                    where job_id=? and row_number=? and status in ('VALID','WARNING')
                    """, outcome, staging.encode(List.of(message)), id, rowNumber[0]);
            return true;
        }
    }

    private void finish(ImportStaging.Job job, UsernamePasswordAuthenticationToken actor, String status) {
        var progress = staging.progress(job);
        staging.jdbc().update("update import_jobs set status=?,finished_at=now() where id=?", status, job.id());
        audit.record("IMPORT", "IMPORT_JOB", job.id(), null,
                Map.of("type", job.type().key(), "created", progress.created(), "skipped", progress.skipped(), "errors", progress.errors()),
                actor, null);
    }
}
