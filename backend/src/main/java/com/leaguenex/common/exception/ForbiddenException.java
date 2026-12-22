package com.leaguenex.common.exception;

public class ForbiddenException extends UnauthorizedOperationException {
    public ForbiddenException(String message) {
        super(message);
    }
}
