package com.finova.security;

import java.util.Set;

/** The logged-in user as read from a valid access token. */
public record AuthenticatedUser(Long id, String email, Set<String> roles) {
}
