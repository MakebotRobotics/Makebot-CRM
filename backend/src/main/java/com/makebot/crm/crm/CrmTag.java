package com.makebot.crm.crm;

import jakarta.persistence.*;

@Entity
@Table(name = "tags")
public class CrmTag {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    public CrmTag() {}
    public CrmTag(String name) { this.name = name; }

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
}
