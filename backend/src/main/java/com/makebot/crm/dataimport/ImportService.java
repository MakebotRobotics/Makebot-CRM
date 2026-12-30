package com.makebot.crm.dataimport;

import com.makebot.crm.common.exception.BusinessRuleException;
import com.makebot.crm.common.exception.ResourceNotFoundException;
import com.makebot.crm.user.UserRepository;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
class ImportService {
    static final Set<String> ROW_STATUS = Set.of("PENDING", "VALID", "WARNING", "ERROR", "DUPLICATE", "CREATED");
    record Columns(List<String> headers, List<List<String>> sampleRows, List<String> targets,
                   List<String> required, Map<String, Integer> mapping, boolean createMissing) {}
    record Mapping(Map<String, Integer> mapping, boolean createMissing) {}
    record Preview(List<ImportStaging.Row> content, int totalElements, int page, int size) {}

    private final ImportStaging staging;
    private final SpreadsheetReader reader;
    private final ImportRecords records;
    private final UserRepository users;
    private final ApplicationEventPublisher events;

    ImportService(ImportStaging staging, SpreadsheetReader reader, ImportRecords records,
                  UserRepository users, ApplicationEventPublisher events) {
        this.staging = staging;
        this.reader = reader;
        this.records = records;
        this.users = users;
        this.events = events;
    }

    @Transactional
    public ImportStaging.Progress upload(MultipartFile file, String name, int headerRow, Authentication actor) {
        var type = TransferType.parse(name);
        long id = staging.jdbc().queryForObject("insert into import_jobs(owner_id,entity_type) values (?,?) returning id",
                Long.class, owner(actor), type.key());
        var buffer = new ArrayList<Object[]>();
        reader.read(file, headerRow, (number, cells) -> {
            if (number == headerRow) {
                staging.jdbc().update("""
                        update import_jobs set headers=cast(? as jsonb),mapping=cast(? as jsonb) where id=?
                        """, staging.encode(cells), staging.encode(type.guess(cells)), id);
                return;
            }
            buffer.add(new Object[]{id, number, staging.encode(cells)});
            if (buffer.size() >= 200) flush(buffer);
        });
        flush(buffer);
        return staging.progress(staging.job(id, false));
    }

    private void flush(List<Object[]> rows) {
        if (rows.isEmpty()) return;
        staging.jdbc().batchUpdate("insert into import_rows(job_id,row_number,cells) values (?,?,cast(? as jsonb))", rows);
        rows.clear();
    }

    Columns columns(long id, Authentication actor) {
        var job = job(id, actor, false);
        return new Columns(job.headers(), staging.rows(id, 1, 5).stream().map(ImportStaging.Row::cells).toList(),
                job.type().fields(), job.type().required(), job.mapping(), job.createMissing());
    }

    @Transactional
    public Columns mapping(long id, Mapping input, Authentication actor) {
        var job = job(id, actor, true);
        editable(job);
        var mapping = input.mapping();
        if (mapping == null || mapping.size() > job.type().fields().size()
                || mapping.entrySet().stream().anyMatch(e -> !job.type().fields().contains(e.getKey())
                || e.getValue() == null || e.getValue() < 0 || e.getValue() >= job.headers().size())
                || new HashSet<>(mapping.values()).size() != mapping.size()) {
            throw new IllegalArgumentException("Map each target to one different spreadsheet column.");
        }
        staging.jdbc().update("""
                update import_jobs set mapping=cast(? as jsonb),create_missing=?,status='MAPPED' where id=?
                """, staging.encode(mapping), input.createMissing(), id);
        staging.jdbc().update("update import_rows set status='PENDING',messages='[]' where job_id=?", id);
        return columns(id, actor);
    }

    @Transactional
    public ImportStaging.Progress validate(long id, Authentication actor) {
        var job = job(id, actor, true);
        editable(job);
        List<String> missing = job.type().required().stream().filter(field -> !job.mapping().containsKey(field)).toList();
        if (!missing.isEmpty()) throw new IllegalArgumentException("Map required fields: " + String.join(", ", missing));
        Set<List<String>> seen = new HashSet<>();
        Set<List<String>> softSeen = new HashSet<>();
        int after = 1;
        while (true) {
            var rows = staging.rows(id, after, 200);
            if (rows.isEmpty()) break;
            var updates = new ArrayList<Object[]>(rows.size());
            for (var row : rows) {
                var check = records.check(job.type(), ImportStaging.fields(job, row), job.createMissing(), seen, softSeen);
                updates.add(new Object[]{check.status(), staging.encode(check.messages()), id, row.rowNumber()});
            }
            staging.jdbc().batchUpdate("""
                    update import_rows set status=?, messages=cast(? as jsonb) where job_id=? and row_number=?
                    """, updates);
            after = rows.getLast().rowNumber();
        }
        staging.jdbc().update("update import_jobs set status='VALIDATED' where id=?", id);
        return staging.progress(staging.job(id, false));
    }

    Preview preview(long id, String status, int page, int size, Authentication actor) {
        var job = job(id, actor, false);
        if (page < 0 || size < 1 || size > 100 || (!status.isEmpty() && !ROW_STATUS.contains(status))) {
            throw new IllegalArgumentException("Invalid preview filter or page.");
        }
        var progress = staging.progress(job);
        return new Preview(staging.preview(id, status, page, size),
                status.isEmpty() ? progress.total() : progress.counts().getOrDefault(status, 0), page, size);
    }

    @Transactional
    public ImportStaging.Progress commit(long id, Authentication actor) {
        var job = job(id, actor, true);
        if (Set.of("QUEUED", "RUNNING", "COMPLETE", "FAILED").contains(job.status())) return staging.progress(job);
        if (!"VALIDATED".equals(job.status())) throw new BusinessRuleException("Validate the import before committing.");
        staging.jdbc().update("update import_jobs set status='QUEUED' where id=?", id);
        events.publishEvent(new ImportWorker.Queued(id));
        return staging.progress(staging.job(id, false));
    }

    ImportStaging.Progress progress(long id, Authentication actor) {
        return staging.progress(job(id, actor, false));
    }

    ImportStaging.Job job(long id, Authentication actor, boolean lock) {
        var job = staging.job(id, lock);
        if (job.owner() != owner(actor)) throw new ResourceNotFoundException("Import job not found");
        return job;
    }

    private long owner(Authentication actor) {
        return users.findByEmailIgnoreCase(actor.getName()).orElseThrow(() -> new ResourceNotFoundException("User not found")).getId();
    }

    private static void editable(ImportStaging.Job job) {
        if (!Set.of("UPLOADED", "MAPPED", "VALIDATED").contains(job.status())) {
            throw new BusinessRuleException("This import has already been committed.");
        }
    }
}
