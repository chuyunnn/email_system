package com.example.mail.repository;

import com.example.mail.entity.MailContent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface MailContentRepository extends JpaRepository<MailContent, Long> {
    Optional<MailContent> findByOwnerUserIdAndContentHash(Long ownerUserId, String contentHash);
}
