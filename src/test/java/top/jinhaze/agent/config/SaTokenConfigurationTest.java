package top.jinhaze.agent.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.Test;
import top.jinhaze.agent.auth.service.LoginSessionService;
import top.jinhaze.agent.config.interceptor.LoginInterceptor;
import top.jinhaze.agent.user.model.SessionUser;

class SaTokenConfigurationTest {
    private final LoginSessionService sessions = mock(LoginSessionService.class);
    private final SaTokenConfiguration configuration =
            new SaTokenConfiguration(sessions, mock(LoginInterceptor.class));

    @Test
    void rolesComeFromValidatedRequestUser() {
        when(sessions.requestUser()).thenReturn(new SessionUser(7L, "user", "user@example.com", 0, null));
        assertEquals(List.of("0"), configuration.stpInterface().getRoleList(7L, "login"));
    }

    @Test
    void missingRequestUserDoesNotGrantRoles() {
        assertEquals(List.of(), configuration.stpInterface().getRoleList(7L, "login"));
    }

    @Test
    void requestUserCannotGrantRolesToAnotherIdentity() {
        when(sessions.requestUser()).thenReturn(new SessionUser(7L, "user", "user@example.com", 2, null));
        assertEquals(List.of(), configuration.stpInterface().getRoleList(8L, "login"));
    }
}
