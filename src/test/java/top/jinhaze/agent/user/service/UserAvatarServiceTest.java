package top.jinhaze.agent.user.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import top.jinhaze.agent.auth.service.LoginSessionService;
import top.jinhaze.agent.common.ApiException;
import top.jinhaze.agent.upload.service.ImageUploadService;
import top.jinhaze.agent.user.mapper.UserMapper;
import top.jinhaze.agent.user.model.SessionUser;
import top.jinhaze.agent.user.model.UserAccount;

class UserAvatarServiceTest {
    private final UserMapper users = mock(UserMapper.class);
    private final ImageUploadService images = mock(ImageUploadService.class);
    private final UserAvatarService avatars = new UserAvatarService(users, images);
    private final MockMultipartFile file = new MockMultipartFile("file", new byte[] {1});
    private final String url = "https://images.example/avatar.png";

    @Test
    void savesProviderUrlAndReturnsReloadedAccount() {
        when(images.upload(file)).thenReturn(new ImageUploadService.UploadedImage(url, "avatar.png", 1, "image/png"));
        when(users.updateAvatar(7L, url)).thenReturn(true);
        when(users.findById(7L)).thenReturn(Optional.of(new UserAccount(7L, "user", "user@example.com", "hash", 0, 0, url)));
        SessionUser result = avatars.update(7L, file);
        assertEquals(url, result.avatarUrl());
        assertEquals(7L, result.id());
        verify(users).updateAvatar(7L, url);
    }

    @Test
    void uploadFailureDoesNotChangeStoredAvatar() {
        when(images.upload(file)).thenThrow(new ApiException(HttpStatus.BAD_GATEWAY, "provider unavailable"));
        assertThrows(ApiException.class, () -> avatars.update(7L, file));
        verifyNoInteractions(users);
    }

    @Test
    void disabledOrMissingUserCannotBeUpdated() {
        when(images.upload(file)).thenReturn(new ImageUploadService.UploadedImage(url, "avatar.png", 1, "image/png"));
        when(users.updateAvatar(7L, url)).thenReturn(false);
        assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(ApiException.class, () -> avatars.update(7L, file)).status());
        verify(users, never()).findById(anyLong());
    }

    @Test
    void renamePreservesAvatarFromValidatedIdentity() {
        LoginSessionService sessions = mock(LoginSessionService.class);
        when(sessions.requestUser()).thenReturn(new SessionUser(7L, "old", "user@example.com", 0, url));
        when(users.updateUsername(7L, "new")).thenReturn(true);
        SessionUser result = new UserService(users, sessions).updateUsername(7L, " new ");
        assertEquals(url, result.avatarUrl());
        assertEquals("new", result.username());
    }
}
