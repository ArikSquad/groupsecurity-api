package eu.mikart.groupsecurity.api.event;

/**
 * Receives lifecycle events emitted by GroupSecurity.
 * <p>Callbacks run on the thread that caused the event. They may run on a
 * server thread or an asynchronous packet thread, depending on the operation.
 */
@FunctionalInterface
public interface GroupSecurityEventListener {
    /**
     * Handles one GroupSecurity event.
     *
     * @param event the event
     */
    void onEvent(GroupSecurityEvent event);
}
