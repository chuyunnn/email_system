package com.example.mail.dto;

import java.util.ArrayList;
import java.util.List;

public class ComposeForm {

    private Long draftId;
    private String toEmails;
    private List<Long> groupIds = new ArrayList<>();
    private String subject;
    private String body;
    private String replyToLogicalMessageId;

    public Long getDraftId() {
        return draftId;
    }

    public void setDraftId(Long draftId) {
        this.draftId = draftId;
    }

    public String getToEmails() {
        return toEmails;
    }

    public void setToEmails(String toEmails) {
        this.toEmails = toEmails;
    }

    public List<Long> getGroupIds() {
        return groupIds;
    }

    public void setGroupIds(List<Long> groupIds) {
        this.groupIds = groupIds;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public String getBody() {
        return body;
    }

    public void setBody(String body) {
        this.body = body;
    }

    public String getReplyToLogicalMessageId() {
        return replyToLogicalMessageId;
    }

    public void setReplyToLogicalMessageId(String replyToLogicalMessageId) {
        this.replyToLogicalMessageId = replyToLogicalMessageId;
    }
}
