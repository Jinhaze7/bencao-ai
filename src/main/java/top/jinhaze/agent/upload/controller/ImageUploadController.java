package top.jinhaze.agent.upload.controller;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import top.jinhaze.agent.common.ApiException;
import top.jinhaze.agent.upload.service.ImageUploadService;

@RestController
@RequestMapping("/api/uploads")
@RequiredArgsConstructor
public class ImageUploadController {
    private static final Logger log = LoggerFactory.getLogger(ImageUploadController.class);
    private final ImageUploadService images;

    @PostMapping(value = "/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ImageUploadService.UploadedImage upload(@RequestPart("file") MultipartFile file,
            @RequestHeader(value = "X-Requested-With", required = false) String requestedWith) {
        if (!"XMLHttpRequest".equals(requestedWith)) {
            log.warn("Business exception: status=FORBIDDEN, message=请通过本站上传图片");
            throw new ApiException(HttpStatus.FORBIDDEN, "请通过本站上传图片");
        }
        return images.upload(file);
    }
}
