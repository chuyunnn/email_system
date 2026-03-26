package com.example.mail.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Entity
@Table(name = "messages", indexes = {
    @Index(name = "idx_messages_owner_box", columnList = "owner_user_id,mailboxType"),
    @Index(name = "idx_messages_logical", columnList = "logicalMessageId")
})
public class Message {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 36)
    private String logicalMessageId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_user_id", nullable = false)
    private UserAccount ownerUser;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MailboxType mailboxType;

    @Column(nullable = false, length = 255)
    private String fromEmail;

    @Column(nullable = false, length = 255)
    private String subject;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "content_id", nullable = false)
    private MailContent content;

    @Column(nullable = false)
    private boolean draft;

    @Column(nullable = false)
    private boolean recalled;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RecallStatus recallStatus = RecallStatus.ACTIVE;

    @Column(length = 36)
    private String replyToLogicalMessageId;

    @Column(length = 1000)
    private String groupNames;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    private Instant sentAt;

    private Instant recallDeadline;

    private Instant recalledAt;

    @OneToMany(mappedBy = "message", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<MessageRecipient> recipients = new ArrayList<>();

    @OneToMany(mappedBy = "message", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<MessageAttachment> attachments = new ArrayList<>();

    public Long getId() {
        return id;
    }

    public String getLogicalMessageId() {
        return logicalMessageId;
    }

    public void setLogicalMessageId(String logicalMessageId) {
        this.logicalMessageId = logicalMessageId;
    }

    public UserAccount getOwnerUser() {
        return ownerUser;
    }

    public void setOwnerUser(UserAccount ownerUser) {
        this.ownerUser = ownerUser;
    }

    public MailboxType getMailboxType() {
        return mailboxType;
    }

    public void setMailboxType(MailboxType mailboxType) {
        this.mailboxType = mailboxType;
    }

    public String getFromEmail() {
        return fromEmail;
    }

    public void setFromEmail(String fromEmail) {
        this.fromEmail = fromEmail;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public MailContent getContent() {
        return content;
    }

    public void setContent(MailContent content) {
        this.content = content;
    }

    public boolean isDraft() {
        return draft;
    }

    public void setDraft(boolean draft) {
        this.draft = draft;
    }

    public boolean isRecalled() {
        return recalled;
    }

    public void setRecalled(boolean recalled) {
        this.recalled = recalled;
    }

    public RecallStatus getRecallStatus() {
        return recallStatus;
    }

    public void setRecallStatus(RecallStatus recallStatus) {
        this.recallStatus = recallStatus;
    }

    public String getReplyToLogicalMessageId() {
        return replyToLogicalMessageId;
    }

    public void setReplyToLogicalMessageId(String replyToLogicalMessageId) {
        this.replyToLogicalMessageId = replyToLogicalMessageId;
    }

    public String getGroupNames() {
        return groupNames;
    }

    public void setGroupNames(String groupNames) {
        this.groupNames = groupNames;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getSentAt() {
        return sentAt;
    }

    public void setSentAt(Instant sentAt) {
        this.sentAt = sentAt;
    }

    public Instant getRecallDeadline() {
        return recallDeadline;
    }

    public void setRecallDeadline(Instant recallDeadline) {
        this.recallDeadline = recallDeadline;
    }

    public Instant getRecalledAt() {
        return recalledAt;
    }

    public void setRecalledAt(Instant recalledAt) {
        this.recalledAt = recalledAt;
    }

    public List<MessageRecipient> getRecipients() {
        return recipients;
    }

    public List<MessageAttachment> getAttachments() {
        return attachments;
    }

    public void addRecipient(MessageRecipient recipient) {
        recipient.setMessage(this);
        this.recipients.add(recipient);
    }

    public void addAttachment(MessageAttachment attachment) {
        attachment.setMessage(this);
        this.attachments.add(attachment);
    }

    public String getRecipientSummary() {
        return recipients.stream().map(MessageRecipient::getRecipientEmail).collect(Collectors.joining(", "));
    }
}
