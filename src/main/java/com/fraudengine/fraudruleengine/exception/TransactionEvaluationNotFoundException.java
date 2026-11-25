package com.fraudengine.fraudruleengine.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.NOT_FOUND)
public class TransactionEvaluationNotFoundException extends RuntimeException {

    public TransactionEvaluationNotFoundException(String message) {
        super(message);
    }
}
