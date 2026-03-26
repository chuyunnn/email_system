package com.example.mail.repository;

import com.example.mail.entity.MailboxType;
import com.example.mail.entity.Message;
import com.example.mail.entity.UserAccount;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface MessageRepository extends JpaRepository<Message, Long> {

    @EntityGraph(attributePaths = {"content", "recipients", "attachments", "attachments.blob"})
    @Query("select m from Message m where m.id = :id")
    Optional<Message> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"content", "recipients", "attachments", "attachments.blob"})
    List<Message> findByOwnerUserAndMailboxTypeOrderByCreatedAtDesc(UserAccount ownerUser, MailboxType mailboxType);

    @EntityGraph(attributePaths = {"content", "recipients", "attachments", "attachments.blob"})
    List<Message> findByLogicalMessageIdAndMailboxType(String logicalMessageId, MailboxType mailboxType);

    @EntityGraph(attributePaths = {"content", "recipients", "attachments", "attachments.blob"})
    Optional<Message> findByLogicalMessageIdAndOwnerUserIdAndMailboxType(String logicalMessageId, Long ownerUserId, MailboxType mailboxType);

    List<Message> findByIdIn(List<Long> ids);
}
