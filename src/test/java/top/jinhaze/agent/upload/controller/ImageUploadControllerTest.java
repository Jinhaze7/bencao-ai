package top.jinhaze.agent.upload.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import top.jinhaze.agent.common.ApiException;
import top.jinhaze.agent.common.ApiExceptionHandler;
import top.jinhaze.agent.upload.service.ImageUploadService;

class ImageUploadControllerTest {
    private ImageUploadService images;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        images = mock(ImageUploadService.class);
        mvc = MockMvcBuilders.standaloneSetup(new ImageUploadController(images))
                .setControllerAdvice(new ApiExceptionHandler()).build();
    }

    @Test
    void returnsCreatedWithPublicMetadata() throws Exception {
        when(images.upload(any())).thenReturn(new ImageUploadService.UploadedImage(
                "https://images.example/test.png", "test.png", 68, "image/png"));
        mvc.perform(multipart("/api/uploads/images").file(new MockMultipartFile("file", new byte[] {1}))
                        .header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.url").value("https://images.example/test.png"))
                .andExpect(jsonPath("$.del").doesNotExist()).andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    void rejectsRequestsWithoutSameOriginHeader() throws Exception {
        mvc.perform(multipart("/api/uploads/images").file(new MockMultipartFile("file", new byte[] {1})))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").isString());
        verifyNoInteractions(images);
    }

    @Test
    void missingFileReturnsConsistentBadRequest() throws Exception {
        mvc.perform(multipart("/api/uploads/images").header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("请使用 file 字段上传有效的文件"));
        verifyNoInteractions(images);
    }

    @Test
    void returnsServiceErrorInExistingApiFormat() throws Exception {
        when(images.upload(any())).thenThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "not configured"));
        mvc.perform(multipart("/api/uploads/images").file(new MockMultipartFile("file", new byte[] {1}))
                        .header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.message").value("not configured"));
    }
}
