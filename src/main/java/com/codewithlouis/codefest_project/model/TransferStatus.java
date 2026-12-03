package com.codewithlouis.codefest_project.model;

/** State of money leaving the platform's Paystack balance. Null on a row means NOT_STARTED. */
public enum TransferStatus {
    NOT_STARTED, PENDING, SUCCESS, FAILED
}
