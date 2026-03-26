package com.example.mail.service;

import com.example.mail.config.MailProperties;
import com.example.mail.dto.RelayAttachmentDto;
import com.example.mail.entity.AttachmentBlob;
import com.example.mail.entity.MessageAttachment;
import com.example.mail.entity.UserAccount;
import com.example.mail.repository.AttachmentBlobRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class AttachmentStorageService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String AES = "AES";
    private static final String AES_GCM = "AES/GCM/NoPadding";

    private final AttachmentBlobRepository attachmentBlobRepository;
    private final MailProperties mailProperties;
    private final SecretKeySpec secretKeySpec;
    private final Path blobDir;
    private final Map<String, Set<String>> allowedExtensionsByMime = Map.of(
        "image/jpeg", Set.of("jpg", "jpeg"),
        "image/png", Set.of("png"),
        "image/gif", Set.of("gif")
    );

    public AttachmentStorageService(AttachmentBlobRepository attachmentBlobRepository, MailProperties mailProperties) {
        this.attachmentBlobRepository = attachmentBlobRepository;
        this.mailProperties = mailProperties;
        byte[] key = Base64.getDecoder().decode(mailProperties.getStorage().getMasterKey());
        this.secretKeySpec = new SecretKeySpec(key, AES);
        this.blobDir = Paths.get(mailProperties.getStorageDir()).resolve("blobs");
        try {
            Files.createDirectories(blobDir);
        } catch (IOException e) {
            throw new IllegalStateException("无法初始化附件目录。", e);
        }
    }

    public List<StoredAttachment> prepareUploaded(UserAccount owner, List<MultipartFile> files) {
        if (files == null || files.isEmpty()) {
            return List.of();
        }
        long totalSize = files.stream().filter(file -> file != null && !file.isEmpty()).mapToLong(MultipartFile::getSize).sum();
        if (totalSize > mailProperties.getAttachment().getMaxTotalSizeBytes()) {
            throw new MailValidationException("附件总大小超出限制。");
        }
        List<StoredAttachment> attachments = new ArrayList<>();
        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) {
                continue;
            }
            if (file.getSize() > mailProperties.getAttachment().getMaxSizeBytes()) {
                throw new MailValidationException("存在超出大小限制的附件。");
            }
            try {
                attachments.add(storeBytes(owner, safeFileName(file.getOriginalFilename()), file.getBytes()));
            } catch (IOException e) {
                throw new MailValidationException("读取上传附件失败。");
            }
        }
        return attachments;
    }

    public List<StoredAttachment> prepareRelay(UserAccount owner, List<RelayAttachmentDto> relayAttachments) {
        if (relayAttachments == null || relayAttachments.isEmpty()) {
            return List.of();
        }
        List<StoredAttachment> attachments = new ArrayList<>();
        long total = 0L;
        for (RelayAttachmentDto attachment : relayAttachments) {
            byte[] bytes = Base64.getDecoder().decode(attachment.base64Content());
            total += bytes.length;
            if (total > mailProperties.getAttachment().getMaxTotalSizeBytes()) {
                throw new MailValidationException("中继附件总大小超出限制。");
            }
            attachments.add(storeBytes(owner, safeFileName(attachment.originalFilename()), bytes));
        }
        return attachments;
    }

    public StoredAttachment duplicateForOwner(UserAccount owner, MessageAttachment sourceAttachment) {
        byte[] bytes = loadBytes(sourceAttachment.getBlob());
        return storeBytes(owner, sourceAttachment.getOriginalFilename(), bytes);
    }

    public byte[] loadAttachment(MessageAttachment attachment) {
        return loadBytes(attachment.getBlob());
    }

    public List<RelayAttachmentDto> toRelayAttachments(List<MessageAttachment> attachments) {
        List<RelayAttachmentDto> payload = new ArrayList<>();
        for (MessageAttachment attachment : attachments) {
            payload.add(new RelayAttachmentDto(
                attachment.getOriginalFilename(),
                attachment.getMimeType(),
                attachment.getSize(),
                Base64.getEncoder().encodeToString(loadBytes(attachment.getBlob()))
            ));
        }
        return payload;
    }

    private StoredAttachment storeBytes(UserAccount owner, String originalFilename, byte[] bytes) {
        validateImage(originalFilename, bytes);
        String hash = sha256(bytes);
        Optional<AttachmentBlob> existing = attachmentBlobRepository.findByOwnerUserIdAndContentHash(owner.getId(), hash);
        AttachmentBlob blob = existing.orElseGet(() -> createBlob(owner, bytes, hash));
        return new StoredAttachment(blob, originalFilename, blob.getMimeType(), bytes.length);
    }

    private AttachmentBlob createBlob(UserAccount owner, byte[] bytes, String hash) {
        try {
            String mimeType = detectMimeType(bytes);
            byte[] iv = new byte[12];
            RANDOM.nextBytes(iv);
            byte[] encrypted = encrypt(bytes, iv);
            String fileName = UUID.randomUUID() + ".bin";
            Path target = blobDir.resolve(fileName).normalize();
            if (!target.startsWith(blobDir)) {
                throw new MailValidationException("非法附件路径。");
            }
            Files.write(target, encrypted);
            AttachmentBlob blob = new AttachmentBlob();
            blob.setOwnerUser(owner);
            blob.setContentHash(hash);
            blob.setMimeType(mimeType);
            blob.setSize(bytes.length);
            blob.setStoragePath(target.toString());
            blob.setEncryptionIv(Base64.getEncoder().encodeToString(iv));
            return attachmentBlobRepository.save(blob);
        } catch (IOException e) {
            throw new MailValidationException("附件落盘失败。");
        }
    }

    private byte[] loadBytes(AttachmentBlob blob) {
        try {
            byte[] encrypted = Files.readAllBytes(Path.of(blob.getStoragePath()));
            byte[] iv = Base64.getDecoder().decode(blob.getEncryptionIv());
            return decrypt(encrypted, iv);
        } catch (IOException e) {
            throw new MailValidationException("附件读取失败。");
        }
    }

    private void validateImage(String originalFilename, byte[] bytes) {
        if (bytes.length == 0) {
            throw new MailValidationException("空附件无法上传。");
        }
        String mimeType = detectMimeType(bytes);
        if (!mailProperties.getAttachment().getAllowedTypes().contains(mimeType)) {
            throw new MailValidationException("仅支持上传图片附件。");
        }
        String extension = extension(originalFilename);
        if (!allowedExtensionsByMime.getOrDefault(mimeType, Set.of()).contains(extension)) {
            throw new MailValidationException("图片扩展名与内容类型不匹配。");
        }
        try (ByteArrayInputStream inputStream = new ByteArrayInputStream(bytes)) {
            BufferedImage image = ImageIO.read(inputStream);
            if (image == null) {
                throw new MailValidationException("无法解析图片内容。");
            }
            if (image.getWidth() > mailProperties.getAttachment().getMaxWidth()
                || image.getHeight() > mailProperties.getAttachment().getMaxHeight()) {
                throw new MailValidationException("图片尺寸超出限制。");
            }
        } catch (IOException e) {
            throw new MailValidationException("图片校验失败。");
        }
    }

    private String detectMimeType(byte[] bytes) {
        try (ByteArrayInputStream inputStream = new ByteArrayInputStream(bytes)) {
            String mimeType = URLConnection.guessContentTypeFromStream(inputStream);
            if (mimeType == null) {
                throw new MailValidationException("无法识别图片类型。");
            }
            return mimeType.toLowerCase(Locale.ROOT);
        } catch (IOException e) {
            throw new MailValidationException("检测图片类型失败。");
        }
    }

    private byte[] encrypt(byte[] plain, byte[] iv) {
        try {
            Cipher cipher = Cipher.getInstance(AES_GCM);
            cipher.init(Cipher.ENCRYPT_MODE, secretKeySpec, new GCMParameterSpec(128, iv));
            return cipher.doFinal(plain);
        } catch (Exception e) {
            throw new MailValidationException("附件加密失败。");
        }
    }

    private byte[] decrypt(byte[] encrypted, byte[] iv) {
        try {
            Cipher cipher = Cipher.getInstance(AES_GCM);
            cipher.init(Cipher.DECRYPT_MODE, secretKeySpec, new GCMParameterSpec(128, iv));
            return cipher.doFinal(encrypted);
        } catch (Exception e) {
            throw new MailValidationException("附件解密失败。");
        }
    }

    private String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(bytes);
            StringBuilder builder = new StringBuilder();
            for (byte item : hashed) {
                builder.append(String.format("%02x", item));
            }
            return builder.toString();
        } catch (Exception e) {
            throw new IllegalStateException("无法计算附件摘要。", e);
        }
    }

    private String safeFileName(String originalFilename) {
        String fileName = originalFilename == null ? "image.bin" : Paths.get(originalFilename).getFileName().toString();
        if (fileName.isBlank()) {
            return "image.bin";
        }
        return fileName.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private String extension(String originalFilename) {
        int dotIndex = originalFilename.lastIndexOf('.');
        if (dotIndex < 0 || dotIndex == originalFilename.length() - 1) {
            return "";
        }
        return originalFilename.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
    }

    public record StoredAttachment(AttachmentBlob blob, String originalFilename, String mimeType, long size) {
        public Instant createdAt() {
            return blob.getCreatedAt();
        }
    }
}
