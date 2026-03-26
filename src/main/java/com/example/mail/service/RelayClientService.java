package com.example.mail.service;

import com.example.mail.config.MailProperties;
import com.example.mail.dto.RelayMailRequest;
import com.example.mail.dto.RelayMailResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class RelayClientService {

    private final RestClient restClient;
    private final MailProperties mailProperties;

    public RelayClientService(RestClient.Builder builder, MailProperties mailProperties) {
        this.restClient = builder.baseUrl(mailProperties.getPeerBaseUrl()).build();
        this.mailProperties = mailProperties;
    }

    public RelayMailResponse relay(RelayMailRequest request) {
        return restClient.post()
            .uri("/internal/relay/messages")
            .contentType(MediaType.APPLICATION_JSON)
            .header("X-Relay-Token", mailProperties.getRelayToken())
            .body(request)
            .retrieve()
            .body(RelayMailResponse.class);
    }

    public void recall(String logicalMessageId) {
        restClient.post()
            .uri("/internal/relay/messages/{logicalMessageId}/recall", logicalMessageId)
            .header("X-Relay-Token", mailProperties.getRelayToken())
            .retrieve()
            .toBodilessEntity();
    }
}
