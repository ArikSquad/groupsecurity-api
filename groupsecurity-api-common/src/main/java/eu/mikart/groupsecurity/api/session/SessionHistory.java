package eu.mikart.groupsecurity.api.session;

import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Read-only access to the session and connection history retained by this GroupSecurity installation.
 * Queries run asynchronously. Session records are available where session tracking was enabled.
 *
 * @since 1.5.1
 */
public interface SessionHistory {
    /** Maximum page size accepted by {@link #search}. */
    int MAX_PAGE_SIZE = 250;

    /**
     * Finds sessions that started in the requested interval, ordered by start time and session ID descending.
     * To continue, pass the returned cursor with the same query. Each page reflects the storage at read time.
     *
     * @param query interval and optional filters
     * @param before cursor returned by the previous page, or null for the first page
     * @param limit maximum records to return, from 1 to {@value #MAX_PAGE_SIZE}
     * @return the pending page
     */
    CompletableFuture<Page> search(Query query, @Nullable Cursor before, int limit);

    /**
     * Finds distinct UUIDs with a recorded network connection, server join, or session start during the interval.
     * This query uses both session tracking and connection history where available.
     *
     * @param range interval to search
     * @return a future with an immutable set of matching UUIDs
     */
    CompletableFuture<Set<UUID>> joinedPlayers(TimeRange range);

    /**
     * A half-open interval over timestamps stored with millisecond precision.
     *
     * @param from inclusive beginning
     * @param until exclusive end
     */
    record TimeRange(Instant from, Instant until) {
        /** Validates the range and its storage precision. */
        public TimeRange {
            if (from.toEpochMilli() >= until.toEpochMilli()
                || from.getNano() % 1_000_000 != 0 || until.getNano() % 1_000_000 != 0) {
                throw new IllegalArgumentException("Expected a non-empty interval with millisecond boundaries");
            }
        }
    }

    /**
     * Filters for a session-history query. All supplied filters must match.
     *
     * @param range session start interval
     * @param playerId player UUID, or null for any player
     * @param serverId recorded server identifier, or null for any server
     */
    record Query(TimeRange range, @Nullable UUID playerId, @Nullable String serverId) {
        /** Validates a query. */
        public Query {
            Objects.requireNonNull(range, "range");
            if (serverId != null && (serverId.isBlank() || serverId.length() > 128)) {
                throw new IllegalArgumentException("Invalid session server identifier");
            }
        }
    }

    /**
     * The exclusive position at which to resume reading the same query.
     *
     * @param startedAt session start timestamp
     * @param sessionId session identifier used to break timestamp ties
     */
    record Cursor(Instant startedAt, int sessionId) {}

    /**
     * A stored player session.
     *
     * @param id session identifier within this installation
     * @param playerId player UUID
     * @param serverId server identifier recorded by the collector
     * @param startedAt session start
     * @param endedAt session end, or null if no end has been recorded
     * @param clientBrand client-reported brand, when collected
     * @param protocolVersion client protocol version, when collected
     */
    record Session(int id, UUID playerId, String serverId, Instant startedAt, @Nullable Instant endedAt,
                   @Nullable String clientBrand, @Nullable Integer protocolVersion) {}

    /**
     * A page of sessions.
     *
     * @param sessions immutable records in newest-first order
     * @param nextCursor position for the next page, or null when the query is exhausted
     */
    record Page(List<Session> sessions, @Nullable Cursor nextCursor) {
        /** Copies the returned records. */
        public Page {
            sessions = List.copyOf(sessions);
        }
    }
}
