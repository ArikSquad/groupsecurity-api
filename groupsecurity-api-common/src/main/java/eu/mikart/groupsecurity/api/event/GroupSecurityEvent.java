package eu.mikart.groupsecurity.api.event;

/**
 * A public event emitted by GroupSecurity.
 */
public interface GroupSecurityEvent {
    /**
     * Returns the event time.
     *
     * @return the event time in epoch milliseconds
     */
    long occurredAtMillis();
}
