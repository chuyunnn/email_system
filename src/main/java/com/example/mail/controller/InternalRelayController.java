package com.example.mail.controller;

import com.example.mail.config.MailProperties;
import com.example.mail.dto.RelayMailRequest;
import com.example.mail.dto.RelayMailResponse;
import com.example.mail.service.MailService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/internal/relay/messages")
public class InternalRelayController {

    private final MailService mailService;
    private final MailProperties mailProperties;

    public InternalRelayController(MailService mailService, MailProperties mailProperties) {
        this.mailService = mailService;
        this.mailProperties = mailProperties;
    }

    @PostMapping
    public RelayMailResponse relay(@RequestHeader("X-Relay-Token") String token,
                                   @RequestBody RelayMailRequest request) {
        validateToken(token);
        return mailService.receiveRelay(request);
    }

    @PostMapping("/{logicalMessageId}/recall")
    public void recall(@RequestHeader("X-Relay-Token") String token,
                       @PathVariable String logicalMessageId) {
        validateToken(token);
        mailService.recallRelay(logicalMessageId);
    }

    private void validateToken(String token) {
        if (!mailProperties.getRelayToken().equals(token)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "非法中继请求");
        }
    }
}
