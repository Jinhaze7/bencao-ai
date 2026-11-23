package top.jinhaze.agent.rag;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import top.jinhaze.agent.common.ApiExceptionHandler;

class RagControllerTest {
    @Test void protectsMutationsAndReturnsDocumentMetadata() throws Exception {
        var rag = mock(RagService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new RagController(rag)).setControllerAdvice(new ApiExceptionHandler()).build();
        var file = new MockMultipartFile("file", "guide.md", "text/plain", new byte[]{65});
        mvc.perform(multipart("/api/admin/knowledge/documents").file(file)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/admin/knowledge/documents/id")).andExpect(status().isForbidden());
        verifyNoInteractions(rag);
        when(rag.upload(any())).thenReturn(new RagService.DocumentInfo("id", "guide.md", 1));
        mvc.perform(multipart("/api/admin/knowledge/documents").file(file).header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.chunks").value(1)).andExpect(jsonPath("$.vector").doesNotExist());
        mvc.perform(multipart("/api/admin/knowledge/documents").header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("请使用 file 字段上传有效的文件"));
    }
}
