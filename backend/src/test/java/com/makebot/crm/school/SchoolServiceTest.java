package com.makebot.crm.school;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import com.makebot.crm.audit.AuditService;
import com.makebot.crm.common.exception.ConcurrentModificationAppException;
import com.makebot.crm.common.exception.DuplicateException;
import com.makebot.crm.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

@ExtendWith(MockitoExtension.class)
class SchoolServiceTest {
    @Mock SchoolRepository schools;
    @Mock SchoolContactPersonRepository people;
    @Mock UserRepository users;
    @Mock AuditService audit;
    @Mock HttpServletRequest request;
    @Mock JdbcTemplate jdbc;

    private SchoolService service() {
        return new SchoolService(schools, people, users, audit, new SchoolMapper(), jdbc);
    }

    @Test void duplicateSchoolIsRejectedBeforeSave() {
        School existing = new School();
        when(schools.findDuplicate("Sunrise School", "Pune", com.makebot.crm.contact.ContactStatus.ACTIVE))
                .thenReturn(Optional.of(existing));
        var request = new SchoolDtos.Create("Sunrise School", "CBSE", "office@sunrise.example", "0205551234",
                "12 Park Road", "Pune", "Maharashtra", "411001", "https://sunrise.example", null, null);
        assertThatThrownBy(() -> service().create(request, null, this.request)).isInstanceOf(DuplicateException.class);
        verify(schools, never()).saveAndFlush(any());
    }

    @Test void staleUpdateIsRejectedWithConflictException() {
        School school = new School();
        when(schools.findById(41L)).thenReturn(Optional.of(school));
        var request = new SchoolDtos.Update("Sunrise School", "CBSE", "office@sunrise.example", "0205551234",
                "12 Park Road", "Pune", "Maharashtra", "411001", "https://sunrise.example", null, null, 99L);
        assertThatThrownBy(() -> service().update(41L, request, null, this.request))
                .isInstanceOf(ConcurrentModificationAppException.class);
    }
}
