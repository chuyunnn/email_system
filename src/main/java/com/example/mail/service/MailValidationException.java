package com.example.mail.service;

public class MailValidationException extends RuntimeException {

    public MailValidationException(String message) {
        super(message);
    }
}
