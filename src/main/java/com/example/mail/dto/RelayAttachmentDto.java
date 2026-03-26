package com.example.mail.dto;

public record RelayAttachmentDto(
    String originalFilename,
    String mimeType,
    long size,
    String base64Content
) {
}
