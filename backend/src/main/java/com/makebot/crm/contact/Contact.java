package com.makebot.crm.contact;

import com.makebot.crm.user.User;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity @Table(name = "contacts") @Inheritance(strategy = InheritanceType.JOINED)
@DiscriminatorColumn(name = "contact_type", discriminatorType = DiscriminatorType.STRING, length = 20)
public abstract class Contact {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "display_name", nullable = false) private String displayName;
    private String email; private String phone;
    @Column(name = "address_line") private String addressLine;
    private String city; private String state;
    @Column(name = "postal_code") private String postalCode;
    private String notes;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "custom_fields", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> customFields = new HashMap<>();
    @Enumerated(EnumType.STRING) @Column(nullable = false) private ContactStatus status = ContactStatus.ACTIVE;
    @Column(name = "archived_at") private Instant archivedAt;
    @Version @Column(nullable = false) private Long version;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "created_by") private User createdBy;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "updated_by") private User updatedBy;
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false) private Instant updatedAt;
    protected Contact() {}
    public Long getId(){return id;} public String getDisplayName(){return displayName;} public void setDisplayName(String v){displayName=v;}
    public String getEmail(){return email;} public void setEmail(String v){email=v;} public String getPhone(){return phone;} public void setPhone(String v){phone=v;}
    public String getAddressLine(){return addressLine;} public void setAddressLine(String v){addressLine=v;} public String getCity(){return city;} public void setCity(String v){city=v;}
    public String getState(){return state;} public void setState(String v){state=v;} public String getPostalCode(){return postalCode;} public void setPostalCode(String v){postalCode=v;}
    public String getNotes(){return notes;} public void setNotes(String v){notes=v;} public Map<String,Object> getCustomFields(){return customFields;} public void setCustomFields(Map<String,Object> v){customFields=v;}
    public ContactStatus getStatus(){return status;} public void setStatus(ContactStatus v){status=v;} public Instant getArchivedAt(){return archivedAt;} public void setArchivedAt(Instant v){archivedAt=v;}
    public Long getVersion(){return version;} public User getCreatedBy(){return createdBy;} public void setCreatedBy(User v){createdBy=v;} public User getUpdatedBy(){return updatedBy;} public void setUpdatedBy(User v){updatedBy=v;}
}
