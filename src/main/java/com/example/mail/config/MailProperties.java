package com.example.mail.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.List;

@Validated
@ConfigurationProperties(prefix = "mail")
public class MailProperties {

    @NotBlank
    private String domain;
    @NotBlank
    private String peerDomain;
    @NotBlank
    private String peerBaseUrl;
    @NotBlank
    private String relayToken;
    @NotBlank
    private String storageDir;
    @Min(1)
    private int recallWindowMinutes = 2;
    private Attachment attachment = new Attachment();
    private Storage storage = new Storage();

    public String getDomain() {
        return domain;
    }

    public void setDomain(String domain) {
        this.domain = domain;
    }

    public String getPeerDomain() {
        return peerDomain;
    }

    public void setPeerDomain(String peerDomain) {
        this.peerDomain = peerDomain;
    }

    public String getPeerBaseUrl() {
        return peerBaseUrl;
    }

    public void setPeerBaseUrl(String peerBaseUrl) {
        this.peerBaseUrl = peerBaseUrl;
    }

    public String getRelayToken() {
        return relayToken;
    }

    public void setRelayToken(String relayToken) {
        this.relayToken = relayToken;
    }

    public String getStorageDir() {
        return storageDir;
    }

    public void setStorageDir(String storageDir) {
        this.storageDir = storageDir;
    }

    public int getRecallWindowMinutes() {
        return recallWindowMinutes;
    }

    public void setRecallWindowMinutes(int recallWindowMinutes) {
        this.recallWindowMinutes = recallWindowMinutes;
    }

    public Attachment getAttachment() {
        return attachment;
    }

    public void setAttachment(Attachment attachment) {
        this.attachment = attachment;
    }

    public Storage getStorage() {
        return storage;
    }

    public void setStorage(Storage storage) {
        this.storage = storage;
    }

    public static class Attachment {
        @Min(1)
        private long maxSizeBytes = 3_145_728;
        @Min(1)
        private long maxTotalSizeBytes = 6_291_456;
        @Min(1)
        private int maxWidth = 5000;
        @Min(1)
        private int maxHeight = 5000;
        @NotEmpty
        private List<String> allowedTypes = new ArrayList<>();

        public long getMaxSizeBytes() {
            return maxSizeBytes;
        }

        public void setMaxSizeBytes(long maxSizeBytes) {
            this.maxSizeBytes = maxSizeBytes;
        }

        public long getMaxTotalSizeBytes() {
            return maxTotalSizeBytes;
        }

        public void setMaxTotalSizeBytes(long maxTotalSizeBytes) {
            this.maxTotalSizeBytes = maxTotalSizeBytes;
        }

        public int getMaxWidth() {
            return maxWidth;
        }

        public void setMaxWidth(int maxWidth) {
            this.maxWidth = maxWidth;
        }

        public int getMaxHeight() {
            return maxHeight;
        }

        public void setMaxHeight(int maxHeight) {
            this.maxHeight = maxHeight;
        }

        public List<String> getAllowedTypes() {
            return allowedTypes;
        }

        public void setAllowedTypes(List<String> allowedTypes) {
            this.allowedTypes = allowedTypes;
        }
    }

    public static class Storage {
        @NotBlank
        private String masterKey;

        public String getMasterKey() {
            return masterKey;
        }

        public void setMasterKey(String masterKey) {
            this.masterKey = masterKey;
        }
    }
}
