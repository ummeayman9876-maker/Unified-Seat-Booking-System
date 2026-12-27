package com.usbs.model;

public record User(long id, String username, String fullName, Role role) {
    public enum Role { CUSTOMER, ADMIN }

    public boolean isAdmin() { return role == Role.ADMIN; }
}
