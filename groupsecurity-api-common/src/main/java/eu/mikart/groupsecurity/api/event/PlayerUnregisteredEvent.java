package eu.mikart.groupsecurity.api.event;

import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.UUID;

/**
 * Emitted after a player's registration is removed or reset.
 *
 * @param playerId the player's persistent identifier
 * @param username the player's current username
 * @param reason why registration was removed
 * @param occurredAtMillis the time registration was removed, in epoch milliseconds
 */
public record PlayerUnregisteredEvent(@NotNull UUID playerId, @NotNull String username,
                                      @NotNull Reason reason, long occurredAtMillis) implements GroupSecurityEvent {
    /** Creates and validates an unregistration event. */
    public PlayerUnregisteredEvent {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(username, "username");
        Objects.requireNonNull(reason, "reason");
    }

    /** The cause of the unregistration. */
    public enum Reason {
        /** The player's password was reset. */
        PASSWORD_RESET,
        /** An administrator removed the player from GroupSecurity. */
        ADMIN_REMOVAL,
        /** The player's group is no longer configured. */
        GROUP_REMOVED
    }
}
