package com.finova.admin;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Writes the append-only audit trail (table audit_logs) for sensitive actions.
 * Never pass passwords, tokens or other secrets into any argument.
 */
@Service
public class AuditLogService {

    private final JdbcTemplate jdbc;

    public AuditLogService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void record(Long actorUserId, String action, String entityType, Long entityId, String ipAddress) {
        jdbc.update("INSERT INTO audit_logs (actor_user_id, action, entity_type, entity_id, ip_address) VALUES (?, ?, ?, ?, ?)",
                actorUserId, action, entityType, entityId, ipAddress);
    }
}
