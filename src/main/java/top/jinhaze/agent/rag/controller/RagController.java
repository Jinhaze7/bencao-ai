package top.jinhaze.agent.rag.controller;

import top.jinhaze.agent.rag.service.RagService;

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

@RestController
@RequestMapping("/api/admin/knowledge/documents")
@SaCheckRole(value = {"1", "2"}, mode = SaMode.OR)
@RequiredArgsConstructor
@Slf4j
public class RagController {
    private final RagService rag;

    @GetMapping
    public List<RagService.DocumentInfo> list() {
        log.debug("收到知识文档列表请求");
        return rag.list();
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public RagService.DocumentInfo upload(@RequestPart("file") MultipartFile file) {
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
