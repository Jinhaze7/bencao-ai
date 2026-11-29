package top.jinhaze.agent.rag.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.annotation.SaMode;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import top.jinhaze.agent.rag.dto.ChunkDetail;
import top.jinhaze.agent.rag.dto.DocumentInfo;
import top.jinhaze.agent.rag.service.RagService;
import top.jinhaze.agent.user.model.UserRole;

@RestController
@RequestMapping("/api/admin/knowledge/documents")
@SaCheckRole(value = {UserRole.SA_ROLE_SUPER_ADMIN, UserRole.SA_ROLE_ADMIN}, mode = SaMode.OR)
@RequiredArgsConstructor
@Slf4j
public class RagController {
    private final RagService rag;

    @GetMapping
    public List<DocumentInfo> list() {
        log.debug("收到知识文档列表请求");
        return rag.list();
    }

    @GetMapping("/{id}/chunks")
    public List<ChunkDetail> chunks(@PathVariable String id) {
        log.debug("收到知识文档分片详情请求：id={}", id);
        return rag.chunks(id);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentInfo upload(@RequestPart("file") MultipartFile file) {
        log.info("收到知识文档上传请求：file={}", file.getOriginalFilename());
        return rag.upload(file);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        log.info("收到知识文档删除请求：id={}", id);
        rag.delete(id);
    }
}
