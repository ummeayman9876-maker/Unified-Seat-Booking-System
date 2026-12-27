package com.usbs.db;

/** Unchecked wrapper for unexpected database errors. */
public class DataException extends RuntimeException {
    public DataException(Throwable cause) { super("Database error: " + cause.getMessage(), cause); }
}
