package eu.mikart.groupsecurity.api.event;

import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.UUID;

/**
 * Emitted after a player completes registration with GroupSecurity.
 *
 * @param playerId the player's persistent identifier
 * @param username the player's current username
 * @param engineId the password engine used for registration
 * @param occurredAtMillis the time of registration, in epoch milliseconds
 */
public record PlayerRegisteredEvent(@NotNull UUID playerId, @NotNull String username,
                                    @NotNull String engineId, long occurredAtMillis) implements GroupSecurityEvent {
    /** Creates and validates a registration event. */
    public PlayerRegisteredEvent {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(username, "username");
        Objects.requireNonNull(engineId, "engineId");
    }
}
