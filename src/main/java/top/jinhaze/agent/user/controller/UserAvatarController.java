package top.jinhaze.agent.user.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import top.jinhaze.agent.auth.service.LoginSessionService;
import top.jinhaze.agent.common.ApiException;
import top.jinhaze.agent.user.model.SessionUser;
import top.jinhaze.agent.user.service.UserAvatarService;

@RestController
@RequestMapping("/api/auth/me/avatar")
@RequiredArgsConstructor
public class UserAvatarController {
    private final UserAvatarService avatars;
    private final LoginSessionService sessions;


    @PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public SessionUser update(@RequestPart("file") MultipartFile file,
            @RequestHeader(value = "X-Requested-With", required = false) String requestedWith) {
        if (!"XMLHttpRequest".equals(requestedWith)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "请通过本站上传头像");
        }
        // 身份只取自登录拦截器校验后的当前用户，不接受客户端指定 userId。
        SessionUser current = sessions.requestUser();
        if (current == null) throw new ApiException(HttpStatus.UNAUTHORIZED, "请先登录");
        SessionUser updated = avatars.update(current.id(), file);
        sessions.updateCurrentUser(updated);
        return updated;
    }
}
