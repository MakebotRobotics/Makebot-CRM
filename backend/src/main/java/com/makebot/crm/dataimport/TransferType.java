package com.makebot.crm.dataimport;

import com.makebot.crm.centre.CentreDtos;
import com.makebot.crm.franchisee.FranchiseeDtos;
import com.makebot.crm.mentor.MentorDtos;
import com.makebot.crm.school.SchoolDtos;
import com.makebot.crm.student.StudentDtos;
import java.util.*;
import java.util.stream.Stream;

public enum TransferType {
    STUDENTS(StudentDtos.Create.class, List.of("firstName"), "firstName lastName email phone dateOfBirth gender gradeClass parentName parentEmail parentPhone school schoolCity centre centreCity address city state notes"),
    MENTORS(MentorDtos.Create.class, List.of("firstName", "email"), "firstName lastName email phone designation specialisation experienceYears school schoolCity centre centreCity city notes"),
    SCHOOLS(SchoolDtos.Create.class, List.of("name"), "name board email phone address city state pinCode website notes"),
    CENTRES(CentreDtos.Create.class, List.of("name"), "name centreType email phone address city state pinCode managerName notes"),
    FRANCHISEES(FranchiseeDtos.Create.class, List.of("name"), "name email phone address city state pinCode legalEntityName ownerName franchiseCode territory gstin pan onboardingDate agreementStartDate agreementEndDate franchiseTier notes");

    private final Class<?> dto;
    private final List<String> required;
    private final List<String> fields;
    private static final Map<String, String> ALIASES = Map.ofEntries(
            Map.entry("mobile", "phone"), Map.entry("mobilephone", "phone"), Map.entry("phonenumber", "phone"),
            Map.entry("pin", "pinCode"), Map.entry("postalcode", "pinCode"), Map.entry("dob", "dateOfBirth"),
            Map.entry("grade", "gradeClass"), Map.entry("class", "gradeClass"), Map.entry("schoolname", "school"),
            Map.entry("centrename", "centre"), Map.entry("centername", "centre"), Map.entry("center", "centre"),
            Map.entry("emailaddress", "email"), Map.entry("specialization", "specialisation"),
            Map.entry("experience", "experienceYears"), Map.entry("schoolboard", "board"));
    public static final Set<String> REFERENCES = Set.of("school", "schoolCity", "centre", "centreCity");
    public static final Set<String> DATES = Set.of("dateOfBirth", "onboardingDate", "agreementStartDate", "agreementEndDate");

    TransferType(Class<?> dto, List<String> required, String fields) {
        this.dto = dto;
        this.required = required;
        this.fields = List.of(fields.split(" "));
    }

    public static TransferType parse(String raw) {
        if (raw != null) for (var type : values()) if (type.key().equalsIgnoreCase(raw)) return type;
        throw new IllegalArgumentException("Choose a supported record type.");
    }

    public String key() { return name().toLowerCase(Locale.ROOT); }
    public String discriminator() { return name().substring(0, name().length() - 1); }
    public Class<?> dto() { return dto; }
    public List<String> fields() { return fields; }
    public List<String> required() { return required; }
    public List<String> exportFields() { return Stream.concat(fields.stream(), Stream.of("id", "status")).toList(); }

    public Map<String, Integer> guess(List<String> headers) {
        var result = new LinkedHashMap<String, Integer>();
        for (int i = 0; i < headers.size(); i++) {
            String key = normalized(headers.get(i));
            String field = ALIASES.get(key);
            if (field == null) field = fields.stream().filter(f -> normalized(f).equals(key)).findFirst().orElse(null);
            if (fields.contains(Objects.toString(field, ""))) result.putIfAbsent(field, i);
        }
        return result;
    }

    private static String normalized(String value) {
        return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}
