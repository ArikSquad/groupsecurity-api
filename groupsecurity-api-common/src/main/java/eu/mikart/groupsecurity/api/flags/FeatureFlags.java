package eu.mikart.groupsecurity.api.flags;

import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Registers code-owned flags and reads policies administered by GroupSecurity. */
public interface FeatureFlags {
    /**
     * Registers definitions without replacing saved policies, then returns effective policies.
     * @param definitions plugin-owned flags with stable, namespaced keys
     * @return effective policies indexed by flag key
     */
    CompletableFuture<Map<String, Policy>> register(Collection<Definition> definitions);

    /**
     * Reads current policies for registered flags. A missing key has no stored definition.
     * @param keys flag keys to read
     * @return effective policies indexed by flag key
     */
    CompletableFuture<Map<String, Policy>> policies(Set<String> keys);

    /** Cohort assigned to a player in a given context. */
    enum Assignment {
        /** The flag is paused or the context matches no release rule. */
        INELIGIBLE,
        /** The player is held back from the feature. */
        CONTROL,
        /** The player can use the feature. */
        TREATMENT
    }

    /**
     * Identity and fallback policy owned by plugin code.
     * @param key stable plugin namespace and flag name separated by a colon
     * @param description description displayed in the dashboard
     * @param defaults policy used until an operator saves an override
     */
    record Definition(String key, String description, Policy defaults) {
        /** Validates the definition and its default policy. */
        public Definition {
            if (key == null || !key.matches("[a-z0-9_-]{1,48}:[a-z0-9_-]{1,63}")) {
                throw new IllegalArgumentException("Expected a namespaced feature flag key");
            }
            if (description == null || description.isBlank() || description.length() > 300) {
                throw new IllegalArgumentException("Expected a description of up to 300 characters");
            }
            Objects.requireNonNull(defaults);
        }
    }

    /**
     * Matches campaign context and specifies the treatment share.
     * @param campaigns eligible campaign IDs, or an empty set for any context
     * @param basisPoints treatment share from 0 to 10,000 inclusive
     */
    record Rule(Set<String> campaigns, int basisPoints) {
        /** Copies and validates the rule. */
        public Rule {
            campaigns = Set.copyOf(campaigns);
            if (campaigns.size() > 100 || campaigns.stream().anyMatch(id -> !id.matches("[a-z0-9_-]{1,64}"))) {
                throw new IllegalArgumentException("Invalid campaign IDs");
            }
            if (basisPoints < 0 || basisPoints > 10_000) {
                throw new IllegalArgumentException("Rollout must be between 0 and 100 percent");
            }
        }
    }

    /**
     * Immutable release policy. The first matching rule sets the rollout percentage.
     * @param enabled whether the flag may assign players to treatment
     * @param rules release rules in evaluation order
     * @param treatment explicit treatment players within matching contexts
     * @param control explicit control players, taking precedence over treatment
     */
    record Policy(boolean enabled, List<Rule> rules, Set<UUID> treatment, Set<UUID> control) {
        /** Copies and validates the policy. */
        public Policy {
            rules = List.copyOf(rules);
            treatment = Set.copyOf(treatment);
            control = Set.copyOf(control);
            if (rules.size() > 50 || treatment.size() > 1000 || control.size() > 1000) {
                throw new IllegalArgumentException("Too many release rules or player overrides");
            }
        }

        /**
         * Creates a paused flag with a full rollout ready to configure.
         * @return a disabled policy
         */
        public static Policy disabled() {
            return new Policy(false, List.of(new Rule(Set.of(), 10_000)), Set.of(), Set.of());
        }

        /**
         * Evaluates a stable cohort for a player. Increasing a rule's percentage only adds players.
         * @param key the flag's stable key
         * @param player the player's persistent UUID
         * @param campaign the campaign being evaluated, if any
         * @return the player's assignment
         */
        public Assignment assignment(String key, UUID player, @Nullable String campaign) {
            if (!enabled) return Assignment.INELIGIBLE;
            for (Rule rule : rules) {
                if (!rule.campaigns().isEmpty() && (campaign == null || !rule.campaigns().contains(campaign))) continue;
                if (control.contains(player)) return Assignment.CONTROL;
                if (treatment.contains(player) || rule.basisPoints() == 10_000) return Assignment.TREATMENT;
                // The bucket depends on player and flag only, so rule and percentage edits preserve it.
                long mixed = player.getMostSignificantBits() ^ Long.rotateLeft(player.getLeastSignificantBits(), 32)
                    ^ ((long) key.hashCode() << 32);
                mixed = (mixed ^ (mixed >>> 30)) * 0xbf58476d1ce4e5b9L;
                mixed = (mixed ^ (mixed >>> 27)) * 0x94d049bb133111ebL;
                return Long.remainderUnsigned(mixed ^ (mixed >>> 31), 10_000) < rule.basisPoints()
                    ? Assignment.TREATMENT : Assignment.CONTROL;
            }
            return Assignment.INELIGIBLE;
        }

        /**
         * Reports whether anyone may use the feature without a player or campaign context.
         * @return whether the first rule allows all players in every context
         */
        public boolean unrestricted() {
            return enabled && control.isEmpty() && !rules.isEmpty()
                && rules.getFirst().campaigns().isEmpty() && rules.getFirst().basisPoints() == 10_000;
        }
    }
}
