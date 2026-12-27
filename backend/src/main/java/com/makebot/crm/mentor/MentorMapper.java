package com.makebot.crm.mentor;

import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class MentorMapper {
    public MentorDtos.Response toResponse(Mentor mentor) {
        return toResponse(mentor, List.of(), List.of());
    }
    public MentorDtos.Response toResponse(Mentor mentor, List<MentorDtos.Summary> schools,
                                          List<MentorDtos.Summary> centres) {
        return new MentorDtos.Response(mentor.getId(), mentor.getFirstName(), mentor.getLastName(),
                mentor.getEmail(), mentor.getPhone(), mentor.getDesignation(), mentor.getSpecialisation(),
                mentor.getExperienceYears(), mentor.getCity(), mentor.getNotes(), mentor.getStatus(),
                mentor.getVersion(), schools, centres);
    }
}
