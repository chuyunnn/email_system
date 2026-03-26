package com.example.mail.dto;

import java.time.Instant;
import java.util.List;

public record RelayMailRequest(
    String logicalMessageId,
    String fromEmail,
    String subject,
    String body,
    String groupNames,
    String replyToLogicalMessageId,
    Instant sentAt,
    Instant recallDeadline,
    List<String> recipientEmails,
    List<RelayAttachmentDto> attachments
) {
}
