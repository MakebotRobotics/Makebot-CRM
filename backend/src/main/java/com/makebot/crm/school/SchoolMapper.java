package com.makebot.crm.school;
import org.springframework.stereotype.Component;

@Component
public class SchoolMapper { public SchoolDtos.Response toResponse(School s){return new SchoolDtos.Response(s.getId(),s.getDisplayName(),s.getBoard(),s.getEmail(),s.getPhone(),s.getAddressLine(),s.getCity(),s.getState(),s.getPostalCode(),s.getWebsite(),s.getNotes(),s.getStatus(),s.getVersion());} public SchoolDtos.PersonResponse toPersonResponse(SchoolContactPerson p){return new SchoolDtos.PersonResponse(p.getId(),p.getName(),p.getDesignation(),p.getEmail(),p.getPhone(),p.isPrimary());} }
