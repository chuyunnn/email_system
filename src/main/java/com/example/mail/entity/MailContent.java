package com.example.mail.entity;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "message_contents", uniqueConstraints = {
    @UniqueConstraint(name = "uk_content_owner_hash", columnNames = {"owner_user_id", "content_hash"})
})
public class MailContent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_user_id", nullable = false)
    private UserAccount ownerUser;

    @Column(name = "content_hash", nullable = false, length = 64)
    private String contentHash;

    @Lob
    @Column(nullable = false)
    private String body;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public Long getId() {
        return id;
    }

    public UserAccount getOwnerUser() {
        return ownerUser;
    }

    public void setOwnerUser(UserAccount ownerUser) {
        this.ownerUser = ownerUser;
    }

    public String getContentHash() {
        return contentHash;
    }

    public void setContentHash(String contentHash) {
        this.contentHash = contentHash;
    }

    public String getBody() {
        return body;
    }

    public void setBody(String body) {
        this.body = body;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
