package eu.mikart.groupsecurity.api.punishment;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Durable moderation records from an external system. Publishers own enforcement and
 * should submit historical records followed by live changes, using the same stable IDs.
 * All timestamps are epoch milliseconds.
 */
public interface PunishmentFeed {
    /** Maximum entry count per publish call. */
    int MAX_BATCH_SIZE = 256;

    /**
     * Publishes at most 256 records. A failed batch may have committed a prefix.
     * Retrying is safe. For each ID, the first write at a given revision wins and only
     * higher revisions replace it. The player, type and creation time must remain stable.
     *
     * @param entries complete record versions to publish
     * @return completion of the database write
     */
    CompletableFuture<Void> publish(List<Entry> entries);

    /**
     * Finds a record by its stable source-local ID, including expired and revoked records.
     *
     * @param id the source-local ID
     * @return the matching record if it exists
     */
    CompletableFuture<Optional<Entry>> find(String id);

    /**
     * Reads a player's records from this source, newest first. Resume with the
     * last entry from the previous page. An empty page indicates the end.
     *
     * @param playerId target player UUID
     * @param before last entry of the previous page, or null for the first page
     * @param limit page size from 1 to 100
     * @return the requested page, including inactive records
     */
    CompletableFuture<List<Entry>> history(UUID playerId, @Nullable Entry before, int limit);

    /** Moderation actions understood by GroupSecurity. */
    enum Type {
        /** Connection ban. */
        BAN,
        /** Chat restriction. */
        MUTE,
        /** Forced disconnect. */
        KICK,
        /** Warning. */
        WARN
    }

    /**
     * A full version of a player moderation record.
     *
     * @param id stable source-local ID
     * @param playerId target player UUID
     * @param type type of moderation action
     * @param actor display name of the issuer
     * @param reason reason shown in moderation history
     * @param createdAt original issue time
     * @param expiresAt expiry time, or null for a permanent action
     * @param active whether the publisher considers the action in effect
     * @param silent whether details require sensitive player access
     * @param removedAt revocation time, if known
     * @param removedBy actor who revoked the action, if known
     * @param removalReason reason for revocation, if known
     * @param revision monotonically increasing version for this ID
     */
    record Entry(String id, UUID playerId, Type type, String actor, String reason, long createdAt,
                 @Nullable Long expiresAt, boolean active, boolean silent, @Nullable Long removedAt,
                 @Nullable String removedBy, @Nullable String removalReason, long revision) {
        /** Validates the published record. */
        public Entry {
            validateId(id);
            Objects.requireNonNull(playerId, "playerId");
            Objects.requireNonNull(type, "type");
            validateText(Objects.requireNonNull(actor, "actor"), 128);
            validateText(Objects.requireNonNull(reason, "reason"), 4096);
            validateText(removedBy, 128);
            validateText(removalReason, 4096);
            if (createdAt < 0 || revision < 0 || (expiresAt != null && expiresAt < createdAt)
                || (removedAt != null && (active || removedAt < createdAt))) {
                throw new IllegalArgumentException("Invalid punishment timestamps, revision or removal state");
            }
        }

        /**
         * Evaluates the active state at the given time.
         * @param time reference time in epoch milliseconds
         * @return whether the entry is active and has yet to expire
         */
        public boolean isActiveAt(long time) {
            return active && (expiresAt == null || expiresAt > time);
        }
    }

    /**
     * Validates lowercase ASCII identifiers for consistent equality across storage engines.
     *
     * @param id source or entry ID
     */
    static void validateId(String id) {
        if (id == null || !id.matches("[a-z0-9][a-z0-9_.-]{0,63}")) {
            throw new IllegalArgumentException("Invalid punishment source or entry ID");
        }
    }

    private static void validateText(@Nullable String value, int maxLength) {
        if (value != null && (value.length() > maxLength || value.indexOf(0) >= 0)) {
            throw new IllegalArgumentException("Invalid punishment text");
        }
    }
}
