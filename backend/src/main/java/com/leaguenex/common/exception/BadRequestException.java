package com.leaguenex.common.exception;

public class BadRequestException extends BusinessRuleException {
    public BadRequestException(String message) {
        super(message);
    }
}
