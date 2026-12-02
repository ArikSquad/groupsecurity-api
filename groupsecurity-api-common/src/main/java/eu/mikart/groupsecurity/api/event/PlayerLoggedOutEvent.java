package eu.mikart.groupsecurity.api.event;

import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.UUID;

/**
 * Emitted after GroupSecurity clears a player's authenticated state.
 *
 * @param playerId the player's persistent identifier
 * @param username the player's current username
 * @param reason why the authenticated state was cleared
 * @param occurredAtMillis the time of logout, in epoch milliseconds
 */
public record PlayerLoggedOutEvent(@NotNull UUID playerId, @NotNull String username,
                                   @NotNull Reason reason, long occurredAtMillis) implements GroupSecurityEvent {
    /** Creates and validates a logout event. */
    public PlayerLoggedOutEvent {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(username, "username");
        Objects.requireNonNull(reason, "reason");
    }

    /** The cause of the logout. */
    public enum Reason {
        /** The player ran the logout command. */
        COMMAND,
        /** The player disconnected from the server. */
        DISCONNECT,
        /** The GroupSecurity authentication system was disabled. */
        SYSTEM_DISABLED,
        /** The player's GroupSecurity account was removed. */
        ACCOUNT_REMOVED
    }
}
