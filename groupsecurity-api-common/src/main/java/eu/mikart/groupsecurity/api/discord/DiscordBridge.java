package eu.mikart.groupsecurity.api.discord;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Integration bridge for external Discord bots (such as DiscordSRV or custom bots)
 * that want to handle GroupSecurity alerts, interactive components, and account linking
 * without enabling GroupSecurity's built-in bot.
 *
 * <p>All types in this API are library-agnostic (no JDA dependency). Alerts provide both
 * the ready-to-send Discord Components V2 JSON payload and structured {@link DiscordAction}
 * metadata so custom bots can either forward the JSON directly or render their own layout.
 */
@SuppressWarnings("unused")
public final class DiscordBridge {

    private final CopyOnWriteArrayList<DiscordAlertHandler> alertHandlers = new CopyOnWriteArrayList<>();
    private final Operations operations;

    /**
     * Creates the Discord bridge bound to the active runtime.
     *
     * @param operations runtime operations backing this bridge
     */
    @ApiStatus.Internal
    public DiscordBridge(@NotNull Operations operations) {
        this.operations = Objects.requireNonNull(operations, "operations");
    }

    /**
     * Registers a handler that receives GroupSecurity Discord alerts.
     *
     * <p>Handlers are invoked in registration order. Returning {@code true} marks the alert
     * as handled by the external bot and prevents GroupSecurity from falling back to the
     * internal bot or configured webhook URL.
     *
     * @param handler the alert handler to register
     * @return a handle that removes the handler when closed
     */
    @NotNull
    public Registration registerAlertHandler(@NotNull DiscordAlertHandler handler) {
        DiscordAlertHandler registered = Objects.requireNonNull(handler, "handler");
        alertHandlers.add(registered);
        AtomicBoolean closed = new AtomicBoolean();
        return () -> {
            if (closed.compareAndSet(false, true)) {
                alertHandlers.remove(registered);
            }
        };
    }

    /**
     * Removes a previously registered alert handler.
     *
     * @param handler the handler to remove
     */
    public void unregisterAlertHandler(@NotNull DiscordAlertHandler handler) {
        alertHandlers.remove(Objects.requireNonNull(handler, "handler"));
    }

    /**
     * Reports whether at least one external alert handler is currently registered.
     *
     * @return {@code true} if an external bot is listening for alerts
     */
    public boolean hasAlertHandlers() {
        return !alertHandlers.isEmpty();
    }

    /**
     * Dispatches an alert to registered external handlers.
     *
     * @param alert the alert to dispatch
     * @return {@code true} if any handler consumed the alert
     */
    @ApiStatus.Internal
    public boolean dispatchAlert(@NotNull DiscordAlert alert) {
        Objects.requireNonNull(alert, "alert");
        boolean handled = false;
        for (DiscordAlertHandler handler : alertHandlers) {
            try {
                if (handler.onAlert(alert)) {
                    handled = true;
                }
            } catch (RuntimeException ignored) {
                // Keep remaining handlers and fallback delivery unaffected by one failing integration.
            }
        }
        return handled;
    }

    /**
     * Reports whether GroupSecurity's built-in Discord bot is currently running.
     *
     * @return {@code true} when the internal bot is connected
     */
    public boolean isInternalBotRunning() {
        return operations.isInternalBotRunning();
    }

    /**
     * Executes a GroupSecurity component interaction (such as a button or overflow menu
     * action item click) received by an external Discord bot.
     *
     * @param request the interaction details
     * @return a future containing the outcome and user-facing message
     */
    @NotNull
    public CompletableFuture<ActionResult> executeAction(@NotNull ActionRequest request) {
        return operations.executeAction(Objects.requireNonNull(request, "request"));
    }

    /**
     * Logs out a player's active GroupSecurity session on behalf of an external Discord bot.
     *
     * @param playerUuid the target player UUID
     * @param actorName the Discord actor display/username
     * @param actorDiscordId the Discord actor user ID
     * @return a future containing the outcome and user-facing message
     */
    @NotNull
    public CompletableFuture<ActionResult> logoutPlayer(
        @NotNull UUID playerUuid,
        @Nullable String actorName,
        @Nullable String actorDiscordId
    ) {
        Objects.requireNonNull(playerUuid, "playerUuid");
        return executeAction(new ActionRequest("gs:auth:logout:" + playerUuid, actorName, actorDiscordId));
    }

    /**
     * Inspects a player's GroupSecurity authentication status for external Discord flows.
     *
     * @param playerUuid the target player UUID
     * @return a future containing the player's current GroupSecurity login status
     * @since 1.6.0
     */
    @NotNull
    public CompletableFuture<LoginStatus> getLoginStatus(@NotNull UUID playerUuid) {
        return operations.getLoginStatus(Objects.requireNonNull(playerUuid, "playerUuid"));
    }

    /**
     * Authenticates a player's GroupSecurity session from an external Discord bot using their
     * configured credential (such as password, PIN, 2FA code, or recovery code).
     *
     * @param playerUuid the target player UUID
     * @param credential the submitted authentication credential
     * @param actorName the Discord actor display/username for audit logging
     * @param actorDiscordId the Discord actor user ID for audit logging
     * @return a future containing the outcome and user-facing message
     * @since 1.6.0
     */
    @NotNull
    public CompletableFuture<ActionResult> loginPlayer(
        @NotNull UUID playerUuid,
        @NotNull String credential,
        @Nullable String actorName,
        @Nullable String actorDiscordId
    ) {
        return operations.loginPlayer(
            Objects.requireNonNull(playerUuid, "playerUuid"),
            Objects.requireNonNull(credential, "credential"),
            actorName,
            actorDiscordId
        );
    }

    /**
     * Looks up the Minecraft UUID linked to a Discord user ID.
     *
     * @param discordUserId the Discord user ID
     * @return a future containing the linked Minecraft UUID if present
     */
    @NotNull
    public CompletableFuture<Optional<UUID>> getLinkedMinecraftUuid(@NotNull String discordUserId) {
        return operations.getLinkedMinecraftUuid(Objects.requireNonNull(discordUserId, "discordUserId"));
    }

    /**
     * Looks up the Discord user ID linked to a Minecraft UUID.
     *
     * @param minecraftUuid the Minecraft player UUID
     * @return a future containing the linked Discord user ID if present
     */
    @NotNull
    public CompletableFuture<Optional<String>> getLinkedDiscordId(@NotNull UUID minecraftUuid) {
        return operations.getLinkedDiscordId(Objects.requireNonNull(minecraftUuid, "minecraftUuid"));
    }

    /**
     * Links a Discord account to a Minecraft account using a generated link code.
     *
     * @param code the link code provided by the player
     * @param discordUserId the Discord user ID claiming the code
     * @param actorName the Discord actor username for audit logging
     * @return a future containing the outcome and user-facing message
     */
    @NotNull
    public CompletableFuture<ActionResult> linkAccount(
        @NotNull String code,
        @NotNull String discordUserId,
        @Nullable String actorName
    ) {
        return operations.linkAccount(
            Objects.requireNonNull(code, "code"),
            Objects.requireNonNull(discordUserId, "discordUserId"),
            actorName
        );
    }

    /**
     * Unlinks any Minecraft account associated with the given Discord user ID.
     *
     * @param discordUserId the Discord user ID to unlink
     * @param actorName the Discord actor username for audit logging
     * @return a future containing the outcome and user-facing message
     */
    @NotNull
    public CompletableFuture<ActionResult> unlinkByDiscordId(
        @NotNull String discordUserId,
        @Nullable String actorName
    ) {
        return operations.unlinkByDiscordId(Objects.requireNonNull(discordUserId, "discordUserId"), actorName);
    }

    /** Clears registered handlers during host shutdown. */
    @ApiStatus.Internal
    public void shutdown() {
        alertHandlers.clear();
    }

    /** Alert categories emitted by GroupSecurity. */
    public enum AlertType {
        /** A player successfully authenticated. */
        LOGIN,
        /** A player failed an authentication attempt. */
        LOGIN_FAILED,
        /** An auto-login attempt was blocked due to an unknown IP. */
        IP_FAILURE,
        /** A player reached the maximum number of failed login attempts. */
        MAX_TRIES,
        /** A player was automatically logged in via a trusted IP. */
        AUTO_LOGIN,
        /** Any custom alert sent via GroupSecurity's webhook helpers. */
        CUSTOM
    }

    /** High-level action kinds associated with interactive components. */
    public enum ActionType {
        /** Logs out the target player's active GroupSecurity session. */
        LOGOUT,
        /** Any other custom interactive component. */
        CUSTOM
    }

    /**
     * Structured description of an interactive component attached to a {@link DiscordAlert}.
     *
     * @param type the action category
     * @param customId the component custom ID (including resolved player UUID)
     * @param label the human-readable button or menu item label
     * @param description optional secondary description (for menu items)
     * @param style Discord button/menu style integer
     * @param targetPlayerUuid the target player UUID if applicable
     */
    public record DiscordAction(
        @NotNull ActionType type,
        @NotNull String customId,
        @NotNull String label,
        @Nullable String description,
        int style,
        @Nullable UUID targetPlayerUuid
    ) {
        /** Validates the action metadata. */
        public DiscordAction {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(customId, "customId");
            Objects.requireNonNull(label, "label");
        }
    }

    /**
     * An alert dispatched by GroupSecurity for rendering by an external Discord bot.
     *
     * @param type the alert category
     * @param playerUuid the player UUID
     * @param playerName the player username
     * @param configuredWebhookUrl the configured webhook URL (if any), allowing bridges to route per channel
     * @param jsonPayload complete placeholder-replaced Discord Components V2 JSON payload
     * @param actions structured list of interactive actions contained in the alert
     */
    public record DiscordAlert(
        @NotNull AlertType type,
        @NotNull UUID playerUuid,
        @NotNull String playerName,
        @Nullable String configuredWebhookUrl,
        @NotNull String jsonPayload,
        @NotNull List<DiscordAction> actions
    ) {
        /** Validates the alert payload and makes the action list immutable. */
        public DiscordAlert {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(playerUuid, "playerUuid");
            Objects.requireNonNull(playerName, "playerName");
            Objects.requireNonNull(jsonPayload, "jsonPayload");
            actions = List.copyOf(Objects.requireNonNull(actions, "actions"));
        }
    }

    /**
     * Incoming component interaction forwarded from an external Discord bot.
     *
     * @param customId the clicked button or menu action item custom ID
     * @param actorName the Discord user display/username
     * @param actorDiscordId the Discord user ID
     */
    public record ActionRequest(
        @NotNull String customId,
        @Nullable String actorName,
        @Nullable String actorDiscordId
    ) {
        /** Validates the action request. */
        public ActionRequest {
            Objects.requireNonNull(customId, "customId");
        }
    }

    /**
     * Outcome returned after executing a Discord action or account linking operation.
     *
     * @param success whether the requested operation succeeded
     * @param title short summary suitable for a Discord embed/container heading
     * @param message user-facing description of the result
     */
    public record ActionResult(boolean success, @NotNull String title, @NotNull String message) {
        /** Validates the action result. */
        public ActionResult {
            Objects.requireNonNull(title, "title");
            Objects.requireNonNull(message, "message");
        }
    }

    /**
     * Snapshot of a player's GroupSecurity authentication state for Discord integrations.
     *
     * @param secured whether the player is managed by GroupSecurity
     * @param registered whether the player has completed initial GroupSecurity registration
     * @param loggedIn whether the player is currently authenticated
     * @param discordLoginSupported whether the player's authentication engine supports credential login from Discord
     * @param engineId the player's configured authentication engine identifier, if secured
     * @since 1.6.0
     */
    public record LoginStatus(
        boolean secured,
        boolean registered,
        boolean loggedIn,
        boolean discordLoginSupported,
        @Nullable String engineId
    ) {}

    /** Callback implemented by external Discord bots to receive GroupSecurity alerts. */
    @FunctionalInterface
    public interface DiscordAlertHandler {
        /**
         * Handles an alert emitted by GroupSecurity.
         *
         * @param alert the alert payload and metadata
         * @return {@code true} if handled and default webhook delivery should be skipped
         */
        boolean onAlert(@NotNull DiscordAlert alert);
    }

    /** Removes a registered alert handler when closed. */
    @FunctionalInterface
    public interface Registration extends AutoCloseable {
        @Override
        void close();
    }

    /** Runtime operations backing {@link DiscordBridge}. */
    @ApiStatus.Internal
    public interface Operations {
        /**
         * Reports whether the internal Discord bot is connected.
         *
         * @return {@code true} when the internal bot is running
         */
        boolean isInternalBotRunning();

        /**
         * Executes a component interaction request.
         *
         * @param request the interaction details
         * @return a future containing the action result
         */
        CompletableFuture<ActionResult> executeAction(ActionRequest request);

        /**
         * Looks up the Minecraft UUID linked to a Discord user ID.
         *
         * @param discordUserId the Discord user ID
         * @return a future containing the linked Minecraft UUID if present
         */
        CompletableFuture<Optional<UUID>> getLinkedMinecraftUuid(String discordUserId);

        /**
         * Looks up the Discord user ID linked to a Minecraft UUID.
         *
         * @param minecraftUuid the Minecraft player UUID
         * @return a future containing the linked Discord user ID if present
         */
        CompletableFuture<Optional<String>> getLinkedDiscordId(UUID minecraftUuid);

        /**
         * Links a Discord account using a link code.
         *
         * @param code the link code provided by the player
         * @param discordUserId the Discord user ID claiming the code
         * @param actorName the Discord actor username for audit logging
         * @return a future containing the link result
         */
        CompletableFuture<ActionResult> linkAccount(String code, String discordUserId, @Nullable String actorName);

        /**
         * Unlinks a Discord account by Discord user ID.
         *
         * @param discordUserId the Discord user ID to unlink
         * @param actorName the Discord actor username for audit logging
         * @return a future containing the unlink result
         */
        CompletableFuture<ActionResult> unlinkByDiscordId(String discordUserId, @Nullable String actorName);

        /**
         * Inspects a player's GroupSecurity authentication status.
         *
         * @param playerUuid the target player UUID
         * @return a future containing the player's login status
         * @since 1.6.0
         */
        default CompletableFuture<LoginStatus> getLoginStatus(UUID playerUuid) {
            return CompletableFuture.completedFuture(new LoginStatus(false, false, false, false, null));
        }

        /**
         * Authenticates a player's GroupSecurity session from Discord.
         *
         * @param playerUuid the target player UUID
         * @param credential the submitted credential
         * @param actorName the Discord actor username for audit logging
         * @param actorDiscordId the Discord actor user ID for audit logging
         * @return a future containing the login result
         * @since 1.6.0
         */
        default CompletableFuture<ActionResult> loginPlayer(
            UUID playerUuid,
            String credential,
            @Nullable String actorName,
            @Nullable String actorDiscordId
        ) {
            return CompletableFuture.completedFuture(
                new ActionResult(false, "Unavailable", "Discord login is unavailable.")
            );
        }
    }
}
