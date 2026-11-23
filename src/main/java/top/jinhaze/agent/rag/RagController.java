package top.jinhaze.agent.rag;

import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.annotation.SaMode;
import java.util.List;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import top.jinhaze.agent.common.ApiException;

@RestController
@RequestMapping("/api/admin/knowledge/documents")
@SaCheckRole(value = {"1", "2"}, mode = SaMode.OR)
@RequiredArgsConstructor
public class RagController {
    private final RagService rag;
    @GetMapping
    public List<RagService.DocumentInfo> list() { return rag.list(); }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public RagService.DocumentInfo upload(@RequestPart("file") MultipartFile file,
            @RequestHeader(value = "X-Requested-With", required = false) String requestedWith) {
        checkHeader(requestedWith);
        return rag.upload(file);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id,
            @RequestHeader(value = "X-Requested-With", required = false) String requestedWith) {
        checkHeader(requestedWith);
        rag.delete(id);
    }

    private void checkHeader(String value) {
        if (!"XMLHttpRequest".equals(value)) throw new ApiException(HttpStatus.FORBIDDEN, "请通过本站管理知识文档");
    }

    @ExceptionHandler(org.springframework.web.multipart.support.MissingServletRequestPartException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public java.util.Map<String, String> missingFile() {
        return java.util.Map.of("message", "请使用 file 字段上传知识文档");
    }
}
