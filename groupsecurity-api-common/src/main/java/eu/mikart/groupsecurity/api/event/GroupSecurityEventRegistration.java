package eu.mikart.groupsecurity.api.event;

/**
 * A registered GroupSecurity event listener.
 */
@FunctionalInterface
public interface GroupSecurityEventRegistration extends AutoCloseable {
    /**
     * Stops delivering events to the listener. Repeated calls have no effect.
     */
    @Override
    void close();
}
