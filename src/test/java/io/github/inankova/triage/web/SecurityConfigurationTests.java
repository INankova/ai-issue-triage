package io.github.inankova.triage.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.UserDetailsManager;

/** The reviewer account comes from configuration, or doesn't exist (ROADMAP P4.5). */
class SecurityConfigurationTests {

    private final SecurityConfiguration configuration = new SecurityConfiguration();

    private final PasswordEncoder encoder = configuration.passwordEncoder();

    @Test
    void createsTheReviewerWithAHashedPassword() {
        UserDetailsManager users =
                configuration.reviewers(new ReviewerProperties("alice", "test-only-password"), encoder);

        UserDetails alice = users.loadUserByUsername("alice");
        assertThat(alice.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_REVIEWER");
        assertThat(alice.getPassword()).startsWith("{bcrypt}").doesNotContain("test-only-password");
        assertThat(encoder.matches("test-only-password", alice.getPassword())).isTrue();
    }

    @Test
    void createsNoAccountWithoutAPassword() {
        // The default local run sets no password: the app stays read-only instead of falling back to a known one.
        UserDetailsManager users = configuration.reviewers(new ReviewerProperties("reviewer", ""), encoder);

        assertThat(users.userExists("reviewer")).isFalse();
    }
}
