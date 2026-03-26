package com.example.mail.repository;

import com.example.mail.entity.AttachmentBlob;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AttachmentBlobRepository extends JpaRepository<AttachmentBlob, Long> {
    Optional<AttachmentBlob> findByOwnerUserIdAndContentHash(Long ownerUserId, String contentHash);
}
