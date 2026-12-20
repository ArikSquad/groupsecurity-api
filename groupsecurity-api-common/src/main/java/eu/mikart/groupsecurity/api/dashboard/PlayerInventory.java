package eu.mikart.groupsecurity.api.dashboard;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletionStage;

/**
 * A read-only inventory history panel for a player profile. GroupSecurity exposes
 * these panels only to viewers with the sensitive player data capability.
 *
 * @param id plugin-qualified identifier
 * @param title panel title
 * @param history paginated snapshot provider
 * @param contents snapshot detail provider
 */
public record PlayerInventory(String id, String title, History history, Contents contents) {
    /** Validates the panel definition. */
    public PlayerInventory {
        if (id == null || !id.matches("[a-z0-9_.-]{1,30}:[a-z0-9_.-]{1,30}")
            || title == null || title.isBlank() || title.length() > 96) {
            throw new IllegalArgumentException("Invalid inventory panel ID or title");
        }
        Objects.requireNonNull(history);
        Objects.requireNonNull(contents);
    }

    /** Supplies a page of snapshots, newest first. */
    @FunctionalInterface
    public interface History {
        /**
         * Loads one page of snapshot history.
         *
         * @param player profile owner
         * @param page zero-based page index
         * @param size maximum number of entries
         * @return asynchronous result, with an empty list for a player without history
         */
        CompletionStage<Page> load(UUID player, int page, int size);
    }

    /** Looks up a snapshot by its provider-defined key. */
    @FunctionalInterface
    public interface Contents {
        /**
         * Loads the contents of a single snapshot.
         *
         * @param player profile owner, which must own the requested snapshot
         * @param key key returned by the history provider
         * @return asynchronous result, with null for a missing snapshot
         */
        CompletionStage<@Nullable Detail> load(UUID player, String key);
    }

    /**
     * A page of snapshot history.
     *
     * @param snapshots entries on the requested page
     * @param hasMore whether another page exists
     */
    public record Page(List<Entry> snapshots, boolean hasMore) {
        /** Copies the page entries. */
        public Page { snapshots = List.copyOf(snapshots); }
    }

    /**
     * Summary data for one snapshot.
     *
     * @param key opaque snapshot key, up to 128 URL-safe characters
     * @param capturedAt capture time in Unix milliseconds
     * @param cause display label for the capture event
     * @param source capture source label
     * @param retained whether the snapshot is retained indefinitely
     * @param marker optional archive or marker name
     */
    public record Entry(String key, long capturedAt, String cause, String source, boolean retained, @Nullable String marker) {}

    /**
     * Snapshot metadata and occupied inventory slots.
     *
     * @param entry snapshot metadata
     * @param world captured dimension or world identifier
     * @param position optional capture coordinates
     * @param health health points
     * @param food food points
     * @param level experience level
     * @param dataVersion Minecraft data version
     * @param inventory occupied player slots in Bukkit order (0–8 hotbar, 9–35 storage, 36–39 armor from feet to head, 40 offhand)
     * @param enderChest occupied ender chest slots (0–26)
     */
    public record Detail(Entry entry, String world, @Nullable Position position, double health, int food,
                         int level, int dataVersion, List<Slot> inventory, List<Slot> enderChest) {
        /** Copies the occupied slot lists. */
        public Detail {
            inventory = List.copyOf(inventory);
            enderChest = List.copyOf(enderChest);
        }
    }

    /**
     * Coordinates within the captured world.
     *
     * @param x X coordinate
     * @param y Y coordinate
     * @param z Z coordinate
     */
    public record Position(double x, double y, double z) {}

    /**
     * Display data for one occupied slot.
     *
     * @param index slot number
     * @param material namespaced Minecraft material key
     * @param name display name
     * @param amount stack count
     * @param details item lore and other display lines
     * @param textureKey optional namespaced texture/model key (defaults to {@code material} when null)
     */
    public record Slot(int index, String material, String name, int amount, List<String> details, @Nullable String textureKey) {
        /** Copies the item display lines. */
        public Slot { details = List.copyOf(details); }

        /**
         * Creates a slot using {@code material} as the texture key.
         * @param index slot number
         * @param material namespaced Minecraft material key
         * @param name display name
         * @param amount stack count
         * @param details item lore and other display lines
         */
        public Slot(int index, String material, String name, int amount, List<String> details) {
            this(index, material, name, amount, details, null);
        }
    }
}
