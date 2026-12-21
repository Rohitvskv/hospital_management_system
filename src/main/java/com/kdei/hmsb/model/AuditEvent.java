package com.kdei.hmsb.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "audit_events")
public class AuditEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private Instant occurredAt;
    @Column(nullable = false) private String actor;
    @Column(nullable = false, length = 64) private String action;
    @Column(nullable = false, length = 64) private String targetType;
    private Long targetId;

    protected AuditEvent() {}
    public AuditEvent(Instant occurredAt, String actor, String action, String targetType, Long targetId) {
        this.occurredAt = occurredAt;
        this.actor = actor;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
    }
    public Long getId() { return id; }
    public Instant getOccurredAt() { return occurredAt; }
    public String getActor() { return actor; }
    public String getAction() { return action; }
    public String getTargetType() { return targetType; }
    public Long getTargetId() { return targetId; }
}
