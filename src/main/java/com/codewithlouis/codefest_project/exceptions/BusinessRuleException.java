package com.codewithlouis.codefest_project.exceptions;

/** The request is understood but not allowed in the current state (400). The message is shown to users. */
public class BusinessRuleException extends RuntimeException {
    public BusinessRuleException(String message) {
        super(message);
    }
}
