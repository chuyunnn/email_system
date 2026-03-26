package com.example.mail.dto;

import com.example.mail.entity.MailboxType;

public record SearchQuery(String term, MailboxType mailboxType) {
}
