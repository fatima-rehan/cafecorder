package com.cafecorder.exception;

// liking or saving a post you shared yourself
public class OwnPostException extends RuntimeException {

    public OwnPostException(String message) {
        super(message);
    }
}
