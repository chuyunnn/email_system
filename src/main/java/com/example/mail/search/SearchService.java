package com.example.mail.search;

import com.example.mail.config.SearchEngineProperties;
import com.example.mail.entity.MailboxType;
import com.example.mail.entity.Message;
import com.example.mail.entity.MessageAttachment;
import com.example.mail.entity.UserAccount;
import com.example.mail.repository.MessageRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.annotation.PostConstruct;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Service
public class SearchService {

    private final SearchEngineProperties properties;
    private final MessageRepository messageRepository;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    public SearchService(SearchEngineProperties properties, MessageRepository messageRepository, ObjectMapper objectMapper) {
        this.properties = properties;
        this.messageRepository = messageRepository;
        this.objectMapper = objectMapper;
    }

    @PostConstruct
    void createIndexIfNeeded() {
        ObjectNode mappings = objectMapper.createObjectNode();
        ObjectNode root = objectMapper.createObjectNode();
        ObjectNode props = mappings.putObject("properties");
        props.putObject("ownerUserId").put("type", "long");
        props.putObject("mailboxType").put("type", "keyword");
        props.putObject("visible").put("type", "boolean");
        props.putObject("subject").put("type", "text");
        props.putObject("body").put("type", "text");
        props.putObject("fromEmail").put("type", "keyword");
        props.putObject("recipients").put("type", "text");
        props.putObject("attachmentNames").put("type", "text");
        root.set("mappings", mappings);
        send("PUT", "/" + properties.getIndexPrefix(), root.toString(), true);
    }

    @Async
    public void indexMessageAsync(Long messageId) {
        messageRepository.findWithDetailsById(messageId).ifPresent(message -> {
            ObjectNode doc = objectMapper.createObjectNode();
            doc.put("ownerUserId", message.getOwnerUser().getId());
            doc.put("mailboxType", message.getMailboxType().name());
            doc.put("visible", isVisible(message));
            doc.put("subject", message.getSubject());
            doc.put("body", message.getContent().getBody());
            doc.put("fromEmail", message.getFromEmail());
            ArrayNode recipients = doc.putArray("recipients");
            message.getRecipients().forEach(recipient -> recipients.add(recipient.getRecipientEmail()));
            ArrayNode attachmentNames = doc.putArray("attachmentNames");
            for (MessageAttachment attachment : message.getAttachments()) {
                attachmentNames.add(attachment.getOriginalFilename());
            }
            send("PUT", "/" + properties.getIndexPrefix() + "/_doc/" + message.getId(), doc.toString(), false);
        });
    }

    public List<Long> search(UserAccount user, MailboxType mailboxType, String term) {
        if (term == null || term.isBlank()) {
            return List.of();
        }
        ObjectNode root = objectMapper.createObjectNode();
        ObjectNode query = root.putObject("query").putObject("bool");
        ArrayNode must = query.putArray("must");
        ObjectNode multiMatch = must.addObject().putObject("multi_match");
        multiMatch.put("query", term);
        multiMatch.put("fuzziness", "AUTO");
        ArrayNode fields = multiMatch.putArray("fields");
        fields.add("subject");
        fields.add("body");
        fields.add("fromEmail");
        fields.add("recipients");
        fields.add("attachmentNames");
        ArrayNode filter = query.putArray("filter");
        filter.addObject().putObject("term").put("ownerUserId", user.getId());
        filter.addObject().putObject("term").put("mailboxType", mailboxType.name());
        filter.addObject().putObject("term").put("visible", true);
        JsonNode response = send("POST", "/" + properties.getIndexPrefix() + "/_search", root.toString(), false);
        if (response == null || response.path("hits").path("hits").isMissingNode()) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>();
        for (JsonNode hit : response.path("hits").path("hits")) {
            ids.add(hit.path("_id").asLong());
        }
        return ids;
    }

    private boolean isVisible(Message message) {
        return !(message.getMailboxType() == MailboxType.INBOX && message.isRecalled());
    }

    private JsonNode send(String method, String path, String body, boolean ignoreErrors) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(properties.getBaseUrl() + path))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body == null ? "" : body))
                .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                if (response.body() == null || response.body().isBlank()) {
                    return null;
                }
                return objectMapper.readTree(response.body());
            }
            if (ignoreErrors) {
                return null;
            }
            throw new IllegalStateException("搜索引擎请求失败: " + response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (!ignoreErrors) {
                throw new IllegalStateException("搜索引擎不可用。", e);
            }
            return null;
        } catch (IOException e) {
            if (!ignoreErrors) {
                throw new IllegalStateException("搜索引擎不可用。", e);
            }
            return null;
        }
    }
}
