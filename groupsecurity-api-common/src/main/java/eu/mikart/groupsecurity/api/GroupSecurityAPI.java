package eu.mikart.groupsecurity.api;

import eu.mikart.groupsecurity.antibot.api.RiskSignalProvider;
import eu.mikart.groupsecurity.antibot.api.TrustModifierProvider;
import eu.mikart.groupsecurity.api.analytics.PlayerFields;
import eu.mikart.groupsecurity.api.analytics.PluginAnalytics;
import eu.mikart.groupsecurity.api.dashboard.DashboardExtensions;
import eu.mikart.groupsecurity.api.flags.FeatureFlags;
import eu.mikart.groupsecurity.api.discord.DiscordBridge;
import eu.mikart.groupsecurity.api.monitoring.Monitoring;
import eu.mikart.groupsecurity.api.punishment.PunishmentFeed;
import eu.mikart.groupsecurity.api.event.GroupSecurityEvent;
import eu.mikart.groupsecurity.api.event.GroupSecurityEventListener;
import eu.mikart.groupsecurity.api.event.GroupSecurityEventRegistration;
import eu.mikart.groupsecurity.user.User;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Entry point for integrations with a running GroupSecurity plugin.
 * <p>Declare GroupSecurity as a plugin dependency and obtain this API during
 * your plugin’s enable phase. Use {@link #isLoaded()} to check whether the
 * host has finished loading data before issuing user lookups.
 * <p>Lookups return futures. Schedule code that accesses game-server state
 * on the thread required by your platform.
 *
 * @see #getInstance()
 * @see #findInstance()
 * @see PluginAnalytics
 * @since 1.0
 */
@SuppressWarnings("unused")
public class GroupSecurityAPI {

	/**
	 * The instance published by the active platform binding.
	 */
	@ApiStatus.Internal
	protected static volatile GroupSecurityAPI instance;
	private final Backend backend;
	private final DashboardExtensions dashboard = new DashboardExtensions();
	private final DiscordBridge discord;
	private final CopyOnWriteArrayList<GroupSecurityEventListener> eventListeners = new CopyOnWriteArrayList<>();

	/**
	 * Creates a facade for a platform runtime.
	 *
	 * @param backend the runtime adapter
	 */
	@ApiStatus.Internal
	protected GroupSecurityAPI(Backend backend) {
		this.backend = Objects.requireNonNull(backend);
		this.discord = new DiscordBridge(Objects.requireNonNull(backend.discordOperations(), "discordOperations"));
	}

	/**
	 * Operations implemented by the platform runtime for this facade.
	 */
	@ApiStatus.Internal
	public interface Backend {
		/**
		 * Reports whether the host has finished loading data.
		 *
		 * @return {@code true} once data is ready
		 */
		boolean isLoaded();

		/**
		 * Provides the runtime operations backing {@link DiscordBridge}.
		 * @return the runtime's Discord bridge operations
		 */
		default DiscordBridge.Operations discordOperations() {
			return new DiscordBridge.Operations() {
				@Override
				public boolean isInternalBotRunning() {
					return false;
				}

				@Override
				public CompletableFuture<DiscordBridge.ActionResult> executeAction(DiscordBridge.ActionRequest request) {
					return CompletableFuture.completedFuture(new DiscordBridge.ActionResult(false, "Unavailable", "Discord bridge actions are unavailable."));
				}

				@Override
				public CompletableFuture<Optional<UUID>> getLinkedMinecraftUuid(String discordUserId) {
					return CompletableFuture.completedFuture(Optional.empty());
				}

				@Override
				public CompletableFuture<Optional<String>> getLinkedDiscordId(UUID minecraftUuid) {
					return CompletableFuture.completedFuture(Optional.empty());
				}

				@Override
				public CompletableFuture<DiscordBridge.ActionResult> linkAccount(String code, String discordUserId, @Nullable String actorName) {
					return CompletableFuture.completedFuture(new DiscordBridge.ActionResult(false, "Unavailable", "Discord account linking is unavailable."));
				}

				@Override
				public CompletableFuture<DiscordBridge.ActionResult> unlinkByDiscordId(String discordUserId, @Nullable String actorName) {
					return CompletableFuture.completedFuture(new DiscordBridge.ActionResult(false, "Unavailable", "Discord account unlinking is unavailable."));
				}
			};
		}

		/**
		 * Opens a punishment feed in the runtime.
		 * @param source validated source ID
		 * @return the runtime's punishment feed
		 */
		default PunishmentFeed punishmentFeed(String source) {
			throw new UnsupportedOperationException("Punishment feeds are unavailable");
		}

		/**
		 * Reads recorded player connections, server joins, and session starts for the interval.
		 *
		 * @param fromEpochMillis inclusive UTC epoch milliseconds
		 * @param untilEpochMillis exclusive UTC epoch milliseconds
		 * @return the pending lookup result
		 */
		default CompletableFuture<Set<UUID>> joinedPlayers(long fromEpochMillis, long untilEpochMillis) {
			return CompletableFuture.failedFuture(new UnsupportedOperationException("Join history is unavailable"));
		}

		/**
		 * Looks up a user by identifier.
		 *
		 * @param uuid the player identifier
		 * @return the pending lookup result
		 */
		CompletableFuture<Optional<User>> getUser(UUID uuid);

		/**
		 * Looks up a user by username.
		 *
		 * @param username the stored username to look up
		 * @return the pending lookup result
		 */
		CompletableFuture<Optional<User>> getUser(String username);

		/**
		 * Registers a custom password engine.
		 *
		 * @param factory the codec factory
		 */
		void registerEngine(PasswordEngineFactory factory);

		/**
		 * Adds a connection risk provider.
		 *
		 * @param provider the provider to add
		 */
		void registerRiskSignalProvider(RiskSignalProvider provider);

		/**
		 * Removes a connection risk provider.
		 *
		 * @param provider the provider to remove
		 */
		void unregisterRiskSignalProvider(RiskSignalProvider provider);

		/**
		 * Adds a trust provider.
		 *
		 * @param provider the provider to add
		 */
		void registerTrustModifierProvider(TrustModifierProvider provider);

		/**
		 * Removes a trust provider.
		 *
		 * @param provider the provider to remove
		 */
		void unregisterTrustModifierProvider(TrustModifierProvider provider);

		/**
		 * Returns the host service for plugin-owned feature flags.
		 * @return the runtime service
		 */
		default FeatureFlags featureFlags() {
			throw new UnsupportedOperationException("Feature flags are unavailable");
		}

		/**
		 * Returns the host service for plugin metrics and error alerting.
		 * @return the runtime monitoring service
		 */
		default Monitoring monitoring() {
			throw new UnsupportedOperationException("Monitoring is unavailable");
		}
	}

	/**
	 * Returns the distinct player UUIDs with a recorded network connection, server join, or session start.
	 * Results reflect the connection and session history retained by this GroupSecurity installation.
	 *
	 * @param from inclusive beginning of the interval
	 * @param until exclusive end of the interval
	 * @return a future with an immutable set of matching player UUIDs
	 * @throws IllegalArgumentException if the interval is empty, reversed, or uses sub-millisecond boundaries
	 * @since 1.5.1
	 */
	@NotNull
	public CompletableFuture<Set<UUID>> joinedPlayers(@NotNull Instant from, @NotNull Instant until) {
		long start = from.toEpochMilli();
		long end = until.toEpochMilli();
		if (start >= end || from.getNano() % 1_000_000 != 0 || until.getNano() % 1_000_000 != 0) {
			throw new IllegalArgumentException("Expected a non-empty join history interval with millisecond boundaries");
		}
		return backend.joinedPlayers(start, end);
	}

	/**
	 * Accesses the host dashboard registry.
	 * @return dashboard extensions for the current host
	 */
	public DashboardExtensions dashboard() {
		return dashboard;
	}

	/**
	 * Registers and reads runtime release policies for plugin-owned features.
	 * @return the feature flag service
	 */
	public FeatureFlags featureFlags() {
		return backend.featureFlags();
	}

	/**
	 * Reports runtime metrics and structured error alerts to the host.
	 * @return the monitoring service
	 */
	@NotNull
	public Monitoring monitoring() {
		return backend.monitoring();
	}

	/**
	 * Accesses the external Discord bot bridge.
	 * <p>Use this to offload GroupSecurity alerts, buttons, overflow menu items, and
	 * account linking to DiscordSRV or a custom bot without enabling the built-in bot.
	 *
	 * @return the Discord bridge for the current host
	 */
	@NotNull
	public DiscordBridge discord() {
		return discord;
	}

	/**
	 * Opens a punishment feed under a stable, plugin-owned source ID.
	 * Use the same ID on servers sharing GroupSecurity storage.
	 *
	 * @param source stable identifier owned by the publishing plugin
	 * @return the source's feed
	 */
	public PunishmentFeed punishmentFeed(String source) {
		PunishmentFeed.validateId(source);
		return backend.punishmentFeed(source);
	}

	/**
	 * Publishes a tab on the running analytics dashboard.
	 *
	 * @param definition the validated tab definition
	 * @return the registration and event capture handle
	 * @throws IllegalStateException if the dashboard is unavailable or its tab limit has been reached
	 * @throws IllegalArgumentException if a tab with this ID already exists
	 * @see PluginAnalytics#register(PluginAnalytics.TabDefinition)
	 */
	@NotNull
	public PluginAnalytics.Tab registerAnalyticsTab(@NotNull PluginAnalytics.TabDefinition definition) {
		return dashboard().registerTab(definition);
	}

	/**
	 * Registers a profile field using the original single-player provider.
	 *
	 * @param id plugin-qualified field ID
	 * @param label display label
	 * @param provider callback for the player's field value
	 * @return a handle that removes the field
	 * @see PlayerFields#register(String, String, Function)
	 */
	@NotNull
	public PlayerFields.Registration registerPlayerField(String id, String label, Function<UUID, @Nullable String> provider) {
		return PlayerFields.register(id, label, provider);
	}

	/**
	 * Returns the API published by the active platform binding.
	 *
	 * @return the registered API instance
	 * @throws NotRegisteredException if no API instance is registered
	 * @see #findInstance()
	 * @since 1.0
	 */
	@NotNull
	public static GroupSecurityAPI getInstance() throws NotRegisteredException {
		GroupSecurityAPI current = instance;
		if (current == null) {
			throw new NotRegisteredException();
		}
		return current;
	}

	/**
	 * Looks up the active API for an optional integration.
	 *
	 * @return the published API, or an empty optional if none is registered
	 * @apiNote Registration and data readiness are separate lifecycle stages.
	 * Use {@link #isLoaded()} to check whether data is ready.
	 */
	@NotNull
	public static Optional<GroupSecurityAPI> findInstance() {
		return Optional.ofNullable(instance);
	}

	/**
	 * Publishes the generic API binding during platform startup.
	 *
	 * @param backend the runtime adapter
	 */
	@ApiStatus.Internal
	public static void register(@NotNull Backend backend) {
		instance = new GroupSecurityAPI(Objects.requireNonNull(backend, "backend"));
	}

	/**
	 * Clears the published API during host shutdown.
	 *
	 * @since 1.0
	 */
	@ApiStatus.Internal
	public static void unregister() {
		GroupSecurityAPI current = instance;
		instance = null;
		if (current != null) {
			current.dashboard.shutdown();
			current.discord.shutdown();
			current.eventListeners.clear();
		}
	}

	/**
	 * Reports whether the host has finished loading its data.
	 *
	 * @return {@code true} if host data is ready
	 * @since 1.0
	 */
	public boolean isLoaded() {
		return backend.isLoaded();
	}

	/**
	 * Looks up a stored user by player identifier.
	 *
	 * @param uuid the player identifier
	 * @return a future containing the user, or an empty optional when no record is returned
	 * @apiNote Future continuations may run on the thread that completes the lookup.
	 * @since 1.0
	 */
	@NotNull
	public CompletableFuture<Optional<User>> getUser(@NotNull UUID uuid) {
		return backend.getUser(uuid);
	}

	/**
	 * Looks up a stored user by username.
	 *
	 * @param username the username to look up
	 * @return a future containing the user, or an empty optional when no record is returned
	 * @see #getUser(UUID)
	 * @since 1.0
	 */
	@NotNull
	public CompletableFuture<Optional<User>> getUser(@NotNull String username) {
		return backend.getUser(username);
	}

	/**
	 * Looks up the stored username for a player identifier.
	 *
	 * @param uuid the player identifier
	 * @return a future containing the username, or an empty optional when unavailable
	 * @see #getUser(UUID)
	 * @since 1.0
	 */
	@NotNull
	public CompletableFuture<Optional<String>> getUsername(@NotNull UUID uuid) {
		return getUser(uuid).thenApply(user -> user.map(User::getName));
	}

	/**
	 * Looks up the player identifier associated with a username.
	 *
	 * @param username the username to look up
	 * @return a future containing the player identifier, or an empty optional when unavailable
	 * @see #getUser(String)
	 * @since 1.0
	 */
	@NotNull
	public CompletableFuture<Optional<UUID>> getUserUuid(@NotNull String username) {
		return getUser(username).thenApply(user -> user.map(User::getUuid));
	}

	/**
	 * Registers a custom authentication engine backed by a shared codec.
	 *
	 * @param factory the factory invoked to create the engine’s codec
	 * @throws IllegalArgumentException if the codec identifier is already registered
	 * @throws NullPointerException if the factory or its result is {@code null}
	 * @see PasswordCodec
	 * @since 1.0
	 */
	public void registerEngine(@NotNull PasswordEngineFactory factory) {
		backend.registerEngine(factory);
	}

	/**
	 * Registers a callback that supplies connection risk signals.
	 *
	 * @param provider the provider to register
	 * @throws NullPointerException if the provider is {@code null}
	 * @see #unregisterRiskSignalProvider(RiskSignalProvider)
	 */
	public void registerRiskSignalProvider(@NotNull RiskSignalProvider provider) {
		backend.registerRiskSignalProvider(Objects.requireNonNull(provider, "provider"));
	}

	/**
	 * Removes a connection risk signal provider. An evaluation already in progress may
	 * still invoke the provider.
	 *
	 * @param provider the previously registered provider
	 */
	public void unregisterRiskSignalProvider(@NotNull RiskSignalProvider provider) {
		backend.unregisterRiskSignalProvider(provider);
	}

	/**
	 * Registers a callback that supplies trust modifiers.
	 *
	 * @param provider the provider to register
	 * @throws NullPointerException if the provider is {@code null}
	 * @see #unregisterTrustModifierProvider(TrustModifierProvider)
	 */
	public void registerTrustModifierProvider(@NotNull TrustModifierProvider provider) {
		backend.registerTrustModifierProvider(Objects.requireNonNull(provider, "provider"));
	}

	/**
	 * Removes a trust modifier provider. An evaluation already in progress may
	 * still invoke the provider.
	 *
	 * @param provider the previously registered provider
	 */
	public void unregisterTrustModifierProvider(@NotNull TrustModifierProvider provider) {
		backend.unregisterTrustModifierProvider(provider);
	}

	/**
	 * Registers a listener for GroupSecurity player lifecycle events.
	 * <p>Callbacks run on the thread that caused the event. They may run on a
	 * server thread or an asynchronous packet thread, depending on the operation.
	 * Schedule platform operations on the appropriate thread.
	 *
	 * @param listener the listener to register
	 * @return a handle that removes the listener when closed
	 * @throws NullPointerException if the listener is {@code null}
	 */
	@NotNull
	public GroupSecurityEventRegistration registerEventListener(@NotNull GroupSecurityEventListener listener) {
		GroupSecurityEventListener registered = Objects.requireNonNull(listener, "listener");
		eventListeners.add(registered);
		AtomicBoolean closed = new AtomicBoolean();
		return () -> {
			if (closed.compareAndSet(false, true)) eventListeners.remove(registered);
		};
	}

	/**
	 * Removes a listener from GroupSecurity player lifecycle events.
	 *
	 * @param listener the listener to remove
	 */
	public void unregisterEventListener(@NotNull GroupSecurityEventListener listener) {
		eventListeners.remove(Objects.requireNonNull(listener, "listener"));
	}

	/**
	 * Delivers an event to listeners registered on the active API instance.
	 *
	 * @param event the event to publish
	 * @param errorHandler handles a listener failure without interrupting the host operation
	 */
	@ApiStatus.Internal
	public static void publishEvent(@NotNull GroupSecurityEvent event, @NotNull Consumer<RuntimeException> errorHandler) {
		GroupSecurityAPI current = instance;
		if (current == null) return;
		for (GroupSecurityEventListener listener : current.eventListeners) {
			try {
				listener.onEvent(event);
			} catch (RuntimeException exception) {
				errorHandler.accept(exception);
			}
		}
	}

	/**
	 * Indicates that no API is registered for the requested platform binding.
	 *
	 * @see #getInstance()
	 * @since 1.0
	 */
	public static final class NotRegisteredException extends IllegalStateException {

		private static final String MESSAGE = """
				Could not access the GroupSecurity API as it has not yet been registered. This could be because:
				1) GroupSecurity has failed to enable successfully
				2) Your plugin isn't set to load after GroupSecurity has
				   (Check if it set as a (soft)depend in plugin.yml or to load: BEFORE in paper-plugin.yml?)
				3) You are attempting to access GroupSecurity on plugin construction/before your plugin has enabled.""";

		NotRegisteredException() {
			super(MESSAGE);
		}

	}
}
