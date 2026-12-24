package com.makebot.crm.audit;

import com.makebot.crm.user.User;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.Immutable;
import org.hibernate.type.SqlTypes;

@Entity @Immutable @Table(name="audit_logs")
public class AuditLog {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="user_id") private User user;
 @Column(name="user_email") private String userEmail; @Column(nullable=false) private String action;
 @Column(name="entity_type",nullable=false) private String entityType; @Column(name="entity_id") private Long entityId;
 @JdbcTypeCode(SqlTypes.JSON) @Column(name="old_values",columnDefinition="jsonb") private Map<String,Object> oldValues;
 @JdbcTypeCode(SqlTypes.JSON) @Column(name="new_values",columnDefinition="jsonb") private Map<String,Object> newValues;
 @Column(name="ip_address") private String ipAddress;
 @Column(name="created_at",nullable=false,insertable=false,updatable=false) private Instant createdAt;
 protected AuditLog(){}
 public AuditLog(User user,String action,String entityType,Long entityId,Map<String,Object> oldValues,Map<String,Object> newValues,String ipAddress){this.user=user;this.userEmail=user==null?null:user.getEmail();this.action=action;this.entityType=entityType;this.entityId=entityId;this.oldValues=oldValues;this.newValues=newValues;this.ipAddress=ipAddress;}
}
