package com.example.mail.service;

import com.example.mail.config.MailProperties;
import com.example.mail.dto.ComposeForm;
import com.example.mail.dto.RelayMailRequest;
import com.example.mail.dto.RelayMailResponse;
import com.example.mail.entity.*;
import com.example.mail.repository.MailContentRepository;
import com.example.mail.repository.MessageAttachmentRepository;
import com.example.mail.repository.MessageRepository;
import com.example.mail.repository.UserAccountRepository;
import com.example.mail.search.SearchService;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class MailService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+$");
    private static final Pattern SPLIT_PATTERN = Pattern.compile("[,;\\s]+");

    private final MessageRepository messageRepository;
    private final MailContentRepository mailContentRepository;
    private final UserAccountRepository userAccountRepository;
    private final MessageAttachmentRepository messageAttachmentRepository;
    private final GroupService groupService;
    private final AttachmentStorageService attachmentStorageService;
    private final RelayClientService relayClientService;
    private final SearchService searchService;
    private final MailProperties mailProperties;

    public MailService(MessageRepository messageRepository,
                       MailContentRepository mailContentRepository,
                       UserAccountRepository userAccountRepository,
                       MessageAttachmentRepository messageAttachmentRepository,
                       GroupService groupService,
                       AttachmentStorageService attachmentStorageService,
                       RelayClientService relayClientService,
                       SearchService searchService,
                       MailProperties mailProperties) {
        this.messageRepository = messageRepository;
        this.mailContentRepository = mailContentRepository;
        this.userAccountRepository = userAccountRepository;
        this.messageAttachmentRepository = messageAttachmentRepository;
        this.groupService = groupService;
        this.attachmentStorageService = attachmentStorageService;
        this.relayClientService = relayClientService;
        this.searchService = searchService;
        this.mailProperties = mailProperties;
    }

    public List<Message> listMailbox(UserAccount owner, MailboxType mailboxType) {
        return messageRepository.findByOwnerUserAndMailboxTypeOrderByCreatedAtDesc(owner, mailboxType);
    }

    public List<Message> search(UserAccount owner, MailboxType mailboxType, String term) {
        List<Long> ids = searchService.search(owner, mailboxType, term);
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, Message> byId = messageRepository.findByIdIn(ids).stream()
            .collect(Collectors.toMap(Message::getId, message -> message));
        List<Message> ordered = new ArrayList<>();
        for (Long id : ids) {
            Message message = byId.get(id);
            if (message != null) {
                ordered.add(message);
            }
        }
        return ordered;
    }

    @Transactional
    public Message saveDraft(UserAccount owner, ComposeForm form, List<MultipartFile> files) {
        Message draft = form.getDraftId() == null ? new Message() : requireOwnedMessage(owner, form.getDraftId());
        if (draft.getId() == null) {
            draft.setLogicalMessageId(UUID.randomUUID().toString());
            draft.setOwnerUser(owner);
            draft.setMailboxType(MailboxType.DRAFT);
            draft.setFromEmail(owner.getEmail());
        }
        draft.setDraft(true);
        draft.setMailboxType(MailboxType.DRAFT);
        draft.setFromEmail(owner.getEmail());
        draft.setSubject(blankSafe(form.getSubject(), "(无主题草稿)"));
        draft.setContent(getOrCreateContent(owner, blankSafe(form.getBody(), "")));
        draft.setReplyToLogicalMessageId(form.getReplyToLogicalMessageId());
        draft.setGroupNames(resolveGroupNames(owner, form.getGroupIds()));
        draft.getRecipients().clear();
        parseRecipients(owner, form).forEach(email -> draft.addRecipient(recipient(email, DeliveryStatus.PENDING)));
        appendAttachments(draft, attachmentStorageService.prepareUploaded(owner, normalizeFiles(files)));
        Message saved = messageRepository.save(draft);
        searchService.indexMessageAsync(saved.getId());
        return saved;
    }

    @Transactional
    public Message send(UserAccount owner, ComposeForm form, List<MultipartFile> files) {
        List<String> recipients = parseRecipients(owner, form);
        if (recipients.isEmpty()) {
            throw new MailValidationException("发送邮件时至少需要一个收件人。");
        }
        Message sent = form.getDraftId() == null ? new Message() : requireOwnedMessage(owner, form.getDraftId());
        if (sent.getId() == null) {
            sent.setLogicalMessageId(UUID.randomUUID().toString());
            sent.setOwnerUser(owner);
        }
        sent.setMailboxType(MailboxType.SENT);
        sent.setDraft(false);
        sent.setFromEmail(owner.getEmail());
        sent.setSubject(blankSafe(form.getSubject(), "(无主题)"));
        sent.setContent(getOrCreateContent(owner, blankSafe(form.getBody(), "")));
        sent.setReplyToLogicalMessageId(form.getReplyToLogicalMessageId());
        sent.setGroupNames(resolveGroupNames(owner, form.getGroupIds()));
        Instant now = Instant.now();
        sent.setSentAt(now);
        sent.setRecallDeadline(now.plusSeconds(mailProperties.getRecallWindowMinutes() * 60L));
        sent.setRecallStatus(RecallStatus.ACTIVE);
        sent.setRecalled(false);
        sent.getRecipients().clear();
        recipients.forEach(email -> sent.addRecipient(recipient(email, DeliveryStatus.PENDING)));
        appendAttachments(sent, attachmentStorageService.prepareUploaded(owner, normalizeFiles(files)));
        Message savedSent = messageRepository.save(sent);

        deliverLocalRecipients(owner, savedSent, recipients, now);
        relayRemoteRecipients(savedSent, recipients);
        Message persisted = messageRepository.save(savedSent);
        searchService.indexMessageAsync(persisted.getId());
        return persisted;
    }

    @Transactional
    public Message viewMessage(UserAccount owner, Long messageId) {
        Message message = requireOwnedMessage(owner, messageId);
        if (message.getMailboxType() == MailboxType.INBOX && !message.getRecipients().isEmpty()) {
            MessageRecipient recipient = message.getRecipients().get(0);
            if (!recipient.isReadFlag()) {
                recipient.setReadFlag(true);
                recipient.setReadAt(Instant.now());
                messageRepository.save(message);
                searchService.indexMessageAsync(message.getId());
            }
        }
        return message;
    }

    @Transactional
    public void recall(UserAccount owner, Long messageId) {
        Message sentMessage = requireOwnedMessage(owner, messageId);
        if (sentMessage.getMailboxType() != MailboxType.SENT) {
            throw new MailValidationException("只有发件箱中的邮件支持撤回。");
        }
        if (sentMessage.getRecallDeadline() == null || Instant.now().isAfter(sentMessage.getRecallDeadline())) {
            throw new MailValidationException("邮件撤回时间已过。");
        }
        sentMessage.setRecalled(true);
        sentMessage.setRecallStatus(RecallStatus.RECALLED);
        sentMessage.setRecalledAt(Instant.now());
        sentMessage.getRecipients().forEach(recipient -> recipient.setDeliveryStatus(DeliveryStatus.RECALLED));

        for (Message inboxMessage : messageRepository.findByLogicalMessageIdAndMailboxType(sentMessage.getLogicalMessageId(), MailboxType.INBOX)) {
            inboxMessage.setRecalled(true);
            inboxMessage.setRecallStatus(RecallStatus.RECALLED);
            inboxMessage.setRecalledAt(Instant.now());
            inboxMessage.getRecipients().forEach(recipient -> {
                recipient.setRecalled(true);
                recipient.setDeliveryStatus(DeliveryStatus.RECALLED);
            });
            Message savedInbox = messageRepository.save(inboxMessage);
            searchService.indexMessageAsync(savedInbox.getId());
        }
        boolean requiresRemoteRecall = sentMessage.getRecipients().stream()
            .anyMatch(recipient -> domainOf(recipient.getRecipientEmail()).equalsIgnoreCase(mailProperties.getPeerDomain()));
        if (requiresRemoteRecall) {
            relayClientService.recall(sentMessage.getLogicalMessageId());
        }
        Message saved = messageRepository.save(sentMessage);
        searchService.indexMessageAsync(saved.getId());
    }

    @Transactional
    public RelayMailResponse receiveRelay(RelayMailRequest request) {
        List<String> delivered = new ArrayList<>();
        Map<String, String> failed = new LinkedHashMap<>();
        for (String recipientEmail : request.recipientEmails()) {
            Optional<UserAccount> recipient = userAccountRepository.findByEmail(recipientEmail.toLowerCase(Locale.ROOT));
            if (recipient.isEmpty()) {
                failed.put(recipientEmail, "收件人不存在");
                continue;
            }
            createInboxMessage(recipient.get(), request.logicalMessageId(), request.fromEmail(), request.subject(), request.body(),
                request.replyToLogicalMessageId(), request.groupNames(), request.sentAt(), request.recallDeadline(),
                List.of(recipientEmail), attachmentStorageService.prepareRelay(recipient.get(), request.attachments()));
            delivered.add(recipientEmail);
        }
        return new RelayMailResponse(delivered, failed);
    }

    @Transactional
    public void recallRelay(String logicalMessageId) {
        for (Message inboxMessage : messageRepository.findByLogicalMessageIdAndMailboxType(logicalMessageId, MailboxType.INBOX)) {
            inboxMessage.setRecalled(true);
            inboxMessage.setRecallStatus(RecallStatus.RECALLED);
            inboxMessage.setRecalledAt(Instant.now());
            inboxMessage.getRecipients().forEach(recipient -> {
                recipient.setRecalled(true);
                recipient.setDeliveryStatus(DeliveryStatus.RECALLED);
            });
            Message saved = messageRepository.save(inboxMessage);
            searchService.indexMessageAsync(saved.getId());
        }
    }

    public MessageAttachment requireAttachment(UserAccount owner, Long attachmentId) {
        return messageAttachmentRepository.findForOwner(attachmentId, owner.getId())
            .orElseThrow(() -> new MailValidationException("附件不存在或无权访问。"));
    }

    public byte[] loadAttachment(MessageAttachment attachment) {
        return attachmentStorageService.loadAttachment(attachment);
    }

    public ComposeForm buildReplyForm(UserAccount owner, Long sourceMessageId) {
        Message source = requireOwnedMessage(owner, sourceMessageId);
        ComposeForm form = new ComposeForm();
        form.setToEmails(source.getFromEmail());
        form.setSubject(source.getSubject().startsWith("Re:") ? source.getSubject() : "Re: " + source.getSubject());
        form.setReplyToLogicalMessageId(source.getLogicalMessageId());
        form.setBody("\n\n---- 原始邮件 ----\n来自: " + source.getFromEmail() + "\n时间: " + source.getSentAt() + "\n\n" + source.getContent().getBody());
        return form;
    }

    public ComposeForm buildDraftForm(UserAccount owner, Long draftId) {
        Message draft = requireOwnedMessage(owner, draftId);
        ComposeForm form = new ComposeForm();
        form.setDraftId(draft.getId());
        form.setSubject(draft.getSubject());
        form.setBody(draft.getContent().getBody());
        form.setToEmails(draft.getRecipients().stream().map(MessageRecipient::getRecipientEmail).collect(Collectors.joining(", ")));
        form.setReplyToLogicalMessageId(draft.getReplyToLogicalMessageId());
        return form;
    }

    private void deliverLocalRecipients(UserAccount sender, Message sentMessage, List<String> recipients, Instant sentAt) {
        for (MessageRecipient recipient : sentMessage.getRecipients()) {
            String recipientDomain = domainOf(recipient.getRecipientEmail());
            if (recipientDomain.equalsIgnoreCase(mailProperties.getDomain())) {
                Optional<UserAccount> recipientUser = userAccountRepository.findByEmail(recipient.getRecipientEmail().toLowerCase(Locale.ROOT));
                if (recipientUser.isEmpty()) {
                    recipient.setDeliveryStatus(DeliveryStatus.FAILED);
                    recipient.setErrorMessage("本地域收件人不存在");
                    continue;
                }
                createInboxMessage(recipientUser.get(), sentMessage.getLogicalMessageId(), sentMessage.getFromEmail(),
                    sentMessage.getSubject(), sentMessage.getContent().getBody(), sentMessage.getReplyToLogicalMessageId(),
                    sentMessage.getGroupNames(), sentAt, sentMessage.getRecallDeadline(), List.of(recipient.getRecipientEmail()),
                    attachmentsForRecipient(recipientUser.get(), sentMessage.getAttachments()));
                recipient.setDeliveryStatus(DeliveryStatus.DELIVERED);
                recipient.setDeliveredAt(sentAt);
            }
        }
    }

    private void relayRemoteRecipients(Message sentMessage, List<String> recipients) {
        List<String> remoteRecipients = recipients.stream()
            .filter(email -> domainOf(email).equalsIgnoreCase(mailProperties.getPeerDomain()))
            .toList();
        if (remoteRecipients.isEmpty()) {
            markUnknownDomains(sentMessage);
            return;
        }
        try {
            RelayMailResponse response = relayClientService.relay(new RelayMailRequest(
                sentMessage.getLogicalMessageId(),
                sentMessage.getFromEmail(),
                sentMessage.getSubject(),
                sentMessage.getContent().getBody(),
                sentMessage.getGroupNames(),
                sentMessage.getReplyToLogicalMessageId(),
                sentMessage.getSentAt(),
                sentMessage.getRecallDeadline(),
                remoteRecipients,
                attachmentStorageService.toRelayAttachments(sentMessage.getAttachments())
            ));
            for (MessageRecipient recipient : sentMessage.getRecipients()) {
                if (response.deliveredRecipients().contains(recipient.getRecipientEmail())) {
                    recipient.setDeliveryStatus(DeliveryStatus.DELIVERED);
                    recipient.setDeliveredAt(Instant.now());
                }
                if (response.failedRecipients().containsKey(recipient.getRecipientEmail())) {
                    recipient.setDeliveryStatus(DeliveryStatus.FAILED);
                    recipient.setErrorMessage(response.failedRecipients().get(recipient.getRecipientEmail()));
                }
            }
        } catch (Exception ex) {
            for (MessageRecipient recipient : sentMessage.getRecipients()) {
                if (domainOf(recipient.getRecipientEmail()).equalsIgnoreCase(mailProperties.getPeerDomain())) {
                    recipient.setDeliveryStatus(DeliveryStatus.FAILED);
                    recipient.setErrorMessage("远端投递失败: " + ex.getMessage());
                }
            }
        }
        markUnknownDomains(sentMessage);
    }

    private void markUnknownDomains(Message sentMessage) {
        for (MessageRecipient recipient : sentMessage.getRecipients()) {
            String domain = domainOf(recipient.getRecipientEmail());
            if (!domain.equalsIgnoreCase(mailProperties.getDomain()) && !domain.equalsIgnoreCase(mailProperties.getPeerDomain())) {
                recipient.setDeliveryStatus(DeliveryStatus.FAILED);
                recipient.setErrorMessage("当前系统仅支持两个本地域互发");
            }
        }
    }

    private List<AttachmentStorageService.StoredAttachment> attachmentsForRecipient(UserAccount recipient, List<MessageAttachment> sourceAttachments) {
        List<AttachmentStorageService.StoredAttachment> attachments = new ArrayList<>();
        for (MessageAttachment sourceAttachment : sourceAttachments) {
            attachments.add(attachmentStorageService.duplicateForOwner(recipient, sourceAttachment));
        }
        return attachments;
    }

    private void createInboxMessage(UserAccount owner,
                                    String logicalMessageId,
                                    String fromEmail,
                                    String subject,
                                    String body,
                                    String replyToLogicalMessageId,
                                    String groupNames,
                                    Instant sentAt,
                                    Instant recallDeadline,
                                    List<String> recipientEmails,
                                    List<AttachmentStorageService.StoredAttachment> attachments) {
        Message inbox = new Message();
        inbox.setLogicalMessageId(logicalMessageId);
        inbox.setOwnerUser(owner);
        inbox.setMailboxType(MailboxType.INBOX);
        inbox.setDraft(false);
        inbox.setFromEmail(fromEmail);
        inbox.setSubject(subject);
        inbox.setContent(getOrCreateContent(owner, body));
        inbox.setReplyToLogicalMessageId(replyToLogicalMessageId);
        inbox.setGroupNames(groupNames);
        inbox.setSentAt(sentAt);
        inbox.setRecallDeadline(recallDeadline);
        recipientEmails.forEach(email -> {
            MessageRecipient recipient = recipient(email, DeliveryStatus.DELIVERED);
            recipient.setDeliveredAt(sentAt);
            inbox.addRecipient(recipient);
        });
        appendAttachments(inbox, attachments);
        Message saved = messageRepository.save(inbox);
        searchService.indexMessageAsync(saved.getId());
    }

    private MailContent getOrCreateContent(UserAccount owner, String body) {
        String hash = sha256(body);
        return mailContentRepository.findByOwnerUserIdAndContentHash(owner.getId(), hash)
            .orElseGet(() -> {
                MailContent content = new MailContent();
                content.setOwnerUser(owner);
                content.setContentHash(hash);
                content.setBody(body);
                return mailContentRepository.save(content);
            });
    }

    private Message requireOwnedMessage(UserAccount owner, Long messageId) {
        Message message = messageRepository.findWithDetailsById(messageId)
            .orElseThrow(() -> new MailValidationException("邮件不存在。"));
        if (!Objects.equals(message.getOwnerUser().getId(), owner.getId())) {
            throw new MailValidationException("无权访问该邮件。");
        }
        return message;
    }

    private List<String> parseRecipients(UserAccount owner, ComposeForm form) {
        LinkedHashSet<String> allRecipients = new LinkedHashSet<>();
        if (form.getToEmails() != null) {
            Arrays.stream(SPLIT_PATTERN.split(form.getToEmails().trim()))
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .map(value -> value.toLowerCase(Locale.ROOT))
                .forEach(email -> {
                    if (!EMAIL_PATTERN.matcher(email).matches()) {
                        throw new MailValidationException("存在非法收件人地址: " + email);
                    }
                    allRecipients.add(email);
                });
        }
        groupService.resolveMembers(owner, form.getGroupIds()).forEach(email -> {
            if (!EMAIL_PATTERN.matcher(email).matches()) {
                throw new MailValidationException("群组中存在非法邮箱地址: " + email);
            }
            allRecipients.add(email.toLowerCase(Locale.ROOT));
        });
        return List.copyOf(allRecipients);
    }

    private String resolveGroupNames(UserAccount owner, List<Long> groupIds) {
        if (groupIds == null || groupIds.isEmpty()) {
            return "";
        }
        return groupService.list(owner).stream()
            .filter(group -> groupIds.contains(group.getId()))
            .map(ContactGroup::getName)
            .collect(Collectors.joining(", "));
    }

    private MessageRecipient recipient(String email, DeliveryStatus status) {
        MessageRecipient recipient = new MessageRecipient();
        recipient.setRecipientEmail(email);
        recipient.setDeliveryStatus(status);
        recipient.setRecipientType(RecipientType.TO);
        return recipient;
    }

    private void appendAttachments(Message message, List<AttachmentStorageService.StoredAttachment> attachments) {
        for (AttachmentStorageService.StoredAttachment attachment : attachments) {
            boolean duplicate = message.getAttachments().stream()
                .anyMatch(existing -> Objects.equals(existing.getBlob().getId(), attachment.blob().getId())
                    && existing.getOriginalFilename().equalsIgnoreCase(attachment.originalFilename()));
            if (duplicate) {
                continue;
            }
            MessageAttachment entity = new MessageAttachment();
            entity.setBlob(attachment.blob());
            entity.setOriginalFilename(attachment.originalFilename());
            entity.setMimeType(attachment.mimeType());
            entity.setSize(attachment.size());
            message.addAttachment(entity);
        }
    }

    private String blankSafe(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }

    private String domainOf(String email) {
        int index = email.indexOf('@');
        return index >= 0 ? email.substring(index + 1) : "";
    }

    private String sha256(String content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(content.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder();
            for (byte item : hashed) {
                builder.append(String.format("%02x", item));
            }
            return builder.toString();
        } catch (Exception e) {
            throw new IllegalStateException("无法计算正文摘要。", e);
        }
    }

    private List<MultipartFile> normalizeFiles(List<MultipartFile> files) {
        return files == null ? List.of() : files;
    }
}
