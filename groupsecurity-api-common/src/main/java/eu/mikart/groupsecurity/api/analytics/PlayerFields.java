package eu.mikart.groupsecurity.api.analytics;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

/** Plugin-provided fields displayed on player profiles. */
public final class PlayerFields {
    private static final List<Field> fields = new CopyOnWriteArrayList<>();

    private PlayerFields() {}

    /**
     * Registers a namespaced field ID such as {@code myplugin:rank}.
     * The provider runs on a dashboard request thread and may return null to omit this field.
     * Values are visible to users with player profile access. Close the registration on plugin disable.
     */
    public static Registration register(String id, String label, Function<UUID, @Nullable String> provider) {
        if (!id.matches("[a-z0-9_.-]{1,48}:[a-z0-9_.-]{1,48}") || label.isBlank() || label.length() > 96) {
            throw new IllegalArgumentException("Invalid player field ID or label");
        }
        var field = new Field(id, label, Objects.requireNonNull(provider));
        synchronized (fields) {
            if (fields.stream().anyMatch(existing -> existing.id().equals(id))) {
                throw new IllegalArgumentException("Player field already registered: " + id);
            }
            fields.add(field);
        }
        return () -> fields.removeIf(existing -> existing == field);
    }

    @ApiStatus.Internal
    public static List<Field> registered() {
        return List.copyOf(fields);
    }

    @ApiStatus.Internal
    public record Field(String id, String label, Function<UUID, @Nullable String> provider) {}

    @FunctionalInterface
    public interface Registration extends AutoCloseable {
        @Override
        void close();
    }
}
