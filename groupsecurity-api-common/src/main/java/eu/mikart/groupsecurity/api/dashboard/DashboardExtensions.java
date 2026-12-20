package eu.mikart.groupsecurity.api.dashboard;

import eu.mikart.groupsecurity.api.analytics.PluginAnalytics;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** Plugin contributions to the GroupSecurity dashboard. Close registrations on plugin disable. */
public final class DashboardExtensions {
    private static final int MAX_FIELDS = 64;
    private static final int MAX_TEXTURE_PROVIDERS = 32;
    private final Map<String, PlayerField> fields = new LinkedHashMap<>();
    private final Map<String, PlayerInventory> inventories = new LinkedHashMap<>();
    private final Map<String, ItemTextureProvider> textureProviders = new LinkedHashMap<>();
    private boolean closed;

    /** Creates the extension registry for a host. */
    @ApiStatus.Internal
    public DashboardExtensions() {}

    /**
     * Registers a tab containing metrics, trends, funnels, flows, heatmaps or chartable tables.
     *
     * @param definition widgets and data sources for the tab
     * @return the registration and event capture handle
     */
    public synchronized PluginAnalytics.Tab registerTab(PluginAnalytics.TabDefinition definition) {
        requireOpen();
        return PluginAnalytics.register(definition);
    }

    /**
     * Registers a field for use on player profiles or in the player directory.
     *
     * @param field field metadata and batch provider
     * @return a handle that removes the field
     * @throws IllegalStateException if the registry has stopped or reached its limit
     * @throws IllegalArgumentException if the ID is already registered
     */
    public synchronized Registration registerPlayerField(PlayerField field) {
        requireOpen();
        Objects.requireNonNull(field, "field");
        if (fields.size() >= MAX_FIELDS) throw new IllegalStateException("Player field limit reached");
        if (fields.putIfAbsent(field.id(), field) != null) {
            throw new IllegalArgumentException("Player field already registered: " + field.id());
        }
        var removed = new AtomicBoolean();
        return () -> {
            if (removed.compareAndSet(false, true)) {
                synchronized (this) {
                    fields.remove(field.id());
                }
            }
        };
    }

    /**
     * Lists the current player field definitions.
     * @return an immutable snapshot of the registered fields
     */
    @ApiStatus.Internal
    public synchronized List<PlayerField> playerFields() {
        return List.copyOf(fields.values());
    }

    /**
     * Registers an inventory history panel on player profiles. Providers run on
     * request workers and may return pending work from their own executor.
     *
     * @param inventory panel metadata and providers
     * @return a handle that removes the panel
     * @throws IllegalStateException if the registry has stopped or reached its limit
     * @throws IllegalArgumentException if the ID is already registered
     */
    public synchronized Registration registerPlayerInventory(PlayerInventory inventory) {
        requireOpen();
        Objects.requireNonNull(inventory, "inventory");
        if (inventories.size() >= 16) throw new IllegalStateException("Inventory panel limit reached");
        if (inventories.putIfAbsent(inventory.id(), inventory) != null) {
            throw new IllegalArgumentException("Inventory panel already registered: " + inventory.id());
        }
        return () -> {
            synchronized (this) {
                if (inventories.get(inventory.id()) == inventory) inventories.remove(inventory.id());
            }
        };
    }

    /**
     * Lists the current inventory panels.
     * @return an immutable copy of the registered panels
     */
    @ApiStatus.Internal
    public synchronized List<PlayerInventory> playerInventories() {
        return List.copyOf(inventories.values());
    }

    /**
     * Registers an item texture provider for dashboard item grids and inventory viewers.
     *
     * @param id plugin-qualified provider identifier (e.g. {@code mikart:pack})
     * @param provider resolver invoked on demand when a texture is requested
     * @return a handle that removes the provider
     * @throws IllegalStateException if the registry has stopped or reached its limit
     * @throws IllegalArgumentException if the ID is invalid or already registered
     */
    public synchronized Registration registerItemTextureProvider(String id, ItemTextureProvider provider) {
        requireOpen();
        Objects.requireNonNull(provider, "provider");
        if (id == null || !id.matches("[a-z0-9_.-]{1,48}:[a-z0-9_.-]{1,48}")) {
            throw new IllegalArgumentException("Invalid texture provider ID");
        }
        if (textureProviders.size() >= MAX_TEXTURE_PROVIDERS) {
            throw new IllegalStateException("Texture provider limit reached");
        }
        if (textureProviders.putIfAbsent(id, provider) != null) {
            throw new IllegalArgumentException("Texture provider already registered: " + id);
        }
        return () -> {
            synchronized (this) {
                if (textureProviders.get(id) == provider) textureProviders.remove(id);
            }
        };
    }

    /**
     * Lists the current item texture providers in registration order.
     * @return an immutable copy of the registered providers
     */
    @ApiStatus.Internal
    public synchronized List<ItemTextureProvider> itemTextureProviders() {
        return List.copyOf(textureProviders.values());
    }

    /** Clears registrations when the host stops. */
    @ApiStatus.Internal
    public synchronized void shutdown() {
        closed = true;
        fields.clear();
        inventories.clear();
        textureProviders.clear();
    }

    private void requireOpen() {
        if (closed) throw new IllegalStateException("Dashboard extensions have stopped");
    }

    /** Player views that display a contributed field. */
    public enum Placement {
        /** Individual player profile. */
        PROFILE,
        /** Individual player profile statistics section only (never shown in the player directory). */
        STATISTICS,
        /** Player directory column. */
        DIRECTORY,
        /** Individual profile and directory column. */
        BOTH
    }

    /** Dashboard permission required to see field metadata and values. */
    public enum Access {
        /** Requires players.read. */
        PLAYER_READ,
        /** Also requires players.sensitive.read. */
        SENSITIVE_PLAYER_READ
    }

    /**
     * A namespaced field and its display locations. Directory columns are opt-in
     * per dashboard viewer. Values are rendered as text and capped at 1024 characters.
     *
     * @param id stable ID qualified by the plugin
     * @param label visible field or column name
     * @param placement views where this field appears
     * @param access permission required to access the field
     * @param values provider for the requested player IDs
     * @param untrusted whether the value comes from an untrusted or self-reported source (e.g. vanilla statistics)
     * @param source optional short label describing where the value originates
     */
    public record PlayerField(
        String id,
        String label,
        Placement placement,
        Access access,
        PlayerValues values,
        boolean untrusted,
        @Nullable String source
    ) {
        /** Validates the field definition. */
        public PlayerField {
            if (id == null || !id.matches("[a-z0-9_.-]{1,48}:[a-z0-9_.-]{1,48}")
                || label == null || label.isBlank() || label.length() > 96) {
                throw new IllegalArgumentException("Invalid player field ID or label");
            }
            Objects.requireNonNull(placement, "placement");
            Objects.requireNonNull(access, "access");
            Objects.requireNonNull(values, "values");
            if (source != null && source.length() > 96) {
                source = source.substring(0, 96);
            }
        }

        /**
         * Creates a trusted field without an explicit source label.
         * @param id field key
         * @param label visible field or column name
         * @param placement views where the field appears
         * @param access permission required to access the field
         * @param values provider for the requested player IDs
         */
        public PlayerField(String id, String label, Placement placement, Access access, PlayerValues values) {
            this(id, label, placement, access, values, false, null);
        }
    }

    /**
     * Runs on a dashboard request thread. The immutable input contains one profile or
     * one page of at most 100 players. Omit unknown values from the result.
     * Keep callbacks thread-safe and return promptly. Use one batched lookup if needed.
     */
    @FunctionalInterface
    public interface PlayerValues {
        /**
         * Loads the values for one request.
         * @param players requested player IDs
         * @return values keyed by player ID
         */
        Map<UUID, String> load(List<UUID> players);
    }

    /** Removes a dashboard contribution when closed. */
    @FunctionalInterface
    public interface Registration extends AutoCloseable {
        @Override
        void close();
    }
}
