package com.cloudestorage.service;

// input invalid (400) — distinct de conflict (409) sau acces interzis (403)
public class InvalidInputException extends ApiException {
    public InvalidInputException(String message) {
        super(400, message);
    }
}
