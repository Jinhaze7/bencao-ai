package top.jinhaze.agent.user.controller;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import top.jinhaze.agent.auth.service.LoginSessionService;
import top.jinhaze.agent.common.ApiExceptionHandler;
import top.jinhaze.agent.user.model.SessionUser;
import top.jinhaze.agent.user.service.UserAvatarService;

class UserAvatarControllerTest {
    private final UserAvatarService avatars = mock(UserAvatarService.class);
    private final LoginSessionService sessions = mock(LoginSessionService.class);
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.standaloneSetup(new UserAvatarController(avatars, sessions))
                .setControllerAdvice(new ApiExceptionHandler()).build();
    }

    @Test
    void onlyUpdatesAuthenticatedIdentityAndRefreshesSession() throws Exception {
        when(sessions.requestUser()).thenReturn(new SessionUser(7L, "user", "user@example.com", 0, null));
        var updated = new SessionUser(7L, "user", "user@example.com", 0, "https://images.example/new.png");
        when(avatars.update(eq(7L), any())).thenReturn(updated);
        mvc.perform(multipart("/api/auth/me/avatar").file(new MockMultipartFile("file", new byte[] {1}))
                        .param("userId", "999").header("X-Requested-With", "XMLHttpRequest")
                        .with(request -> { request.setMethod("PUT"); return request; }))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.avatarUrl").value(updated.avatarUrl()));
        verify(sessions).updateCurrentUser(updated);
        verify(avatars, never()).update(eq(999L), any());
    }

    @Test
    void missingLoginDoesNotUpload() throws Exception {
        mvc.perform(multipart("/api/auth/me/avatar").file(new MockMultipartFile("file", new byte[] {1}))
                        .header("X-Requested-With", "XMLHttpRequest")
                        .with(request -> { request.setMethod("PUT"); return request; }))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(avatars);
    }

    @Test
    void missingWriteHeaderDoesNotUpload() throws Exception {
        mvc.perform(multipart("/api/auth/me/avatar").file(new MockMultipartFile("file", new byte[] {1}))
                        .with(request -> { request.setMethod("PUT"); return request; }))
                .andExpect(status().isForbidden());
        verifyNoInteractions(avatars);
    }
}
