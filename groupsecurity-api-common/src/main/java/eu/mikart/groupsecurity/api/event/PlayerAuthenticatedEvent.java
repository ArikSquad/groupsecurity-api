package eu.mikart.groupsecurity.api.event;

import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.UUID;

/**
 * Emitted after GroupSecurity marks a player as authenticated.
 *
 * @param playerId the player's persistent identifier
 * @param username the player's current username
 * @param method the authentication method, such as a password engine ID or an automatic login method
 * @param occurredAtMillis the time of authentication, in epoch milliseconds
 */
public record PlayerAuthenticatedEvent(@NotNull UUID playerId, @NotNull String username,
                                       @NotNull String method, long occurredAtMillis) implements GroupSecurityEvent {
    /** Creates and validates an authentication event. */
    public PlayerAuthenticatedEvent {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(username, "username");
        Objects.requireNonNull(method, "method");
    }
}
