package com.example.mail.dto;

import java.util.List;
import java.util.Map;

public record RelayMailResponse(
    List<String> deliveredRecipients,
    Map<String, String> failedRecipients
) {
}
