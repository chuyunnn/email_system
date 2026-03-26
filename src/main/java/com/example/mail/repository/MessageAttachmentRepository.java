package com.example.mail.repository;

import com.example.mail.entity.MessageAttachment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface MessageAttachmentRepository extends JpaRepository<MessageAttachment, Long> {

    @Query("select a from MessageAttachment a join fetch a.blob join fetch a.message m where a.id = :id and m.ownerUser.id = :ownerUserId")
    Optional<MessageAttachment> findForOwner(Long id, Long ownerUserId);
}
