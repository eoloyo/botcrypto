package eu.simpl.vocabulary.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;

class AuthContextTest {

    @Test
    void adminRoleGrantsAdminAndAnyRole() {
        AuthContext context = new AuthContext("sub", "creator", Set.of(AuthContext.Roles.ADMIN));
        assertThat(context.isAdmin()).isTrue();
        assertThat(context.hasAnyRole()).isTrue();
    }

    @Test
    void viewerRoleGrantsAnyRoleButNotAdmin() {
        AuthContext context = new AuthContext("sub", "creator", Set.of(AuthContext.Roles.VIEWER));
        assertThat(context.isAdmin()).isFalse();
        assertThat(context.hasAnyRole()).isTrue();
    }

    @Test
    void noRolesGrantNothing() {
        AuthContext context = new AuthContext("sub", "creator", Set.of());
        assertThat(context.isAdmin()).isFalse();
        assertThat(context.hasAnyRole()).isFalse();
    }

    @Test
    void unknownRoleGrantsNothing() {
        AuthContext context = new AuthContext("sub", "creator", Set.of("SOMETHING_ELSE"));
        assertThat(context.isAdmin()).isFalse();
        assertThat(context.hasAnyRole()).isFalse();
    }

    @Test
    void roleConstantsAreTheDecidedOnes() {
        assertThat(AuthContext.Roles.ADMIN).isEqualTo("GA_VOCABULARY_ADMIN");
        assertThat(AuthContext.Roles.VIEWER).isEqualTo("GA_VOCABULARY_VIEWER");
    }

    @Test
    void recordAccessorsReturnTheConstructionValues() {
        Set<String> roles = Set.of(AuthContext.Roles.ADMIN);
        AuthContext context = new AuthContext("sub", "creator", roles);
        assertThat(context.subject()).isEqualTo("sub");
        assertThat(context.createdBy()).isEqualTo("creator");
        assertThat(context.roles()).isSameAs(roles);
    }
}
