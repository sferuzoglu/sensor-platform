package com.sefa.alarm.infrastructure;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "outbox")
public class OutboxEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String eventId;

    private String messageKey;

    private String payload;

    @Column(insertable = false, updatable = false)
    private Instant createdAt;

    private Instant publishedAt;

    protected OutboxEntity() {
    }

    public OutboxEntity(String eventId, String messageKey, String payload) {

        this.eventId = eventId;
        this.messageKey = messageKey;
        this.payload = payload;
    }

    public void markPublished(Instant at) {

        this.publishedAt = at;
    }

    public String getMessageKey() {
        return messageKey;
    }

    public String getEventId() {
        return eventId;
    }

    public String getPayload() {
        return payload;
    }

}
