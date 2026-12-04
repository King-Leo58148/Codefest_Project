package com.codewithlouis.codefest_project.exceptions;

/** A service we depend on did not answer (503). The message is shown to users. */
public class ServiceUnavailableException extends RuntimeException {
    public ServiceUnavailableException(String message) {
        super(message);
    }
}
