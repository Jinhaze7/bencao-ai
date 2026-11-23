package top.jinhaze.agent.user.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import top.jinhaze.agent.common.ApiException;
import top.jinhaze.agent.upload.service.ImageUploadService;
import top.jinhaze.agent.user.mapper.UserMapper;
import top.jinhaze.agent.user.model.SessionUser;

@Service
public class UserAvatarService {
    private final UserMapper users;
    private final ImageUploadService images;

    public UserAvatarService(UserMapper users, ImageUploadService images) {
        this.users = users;
        this.images = images;
    }

    public SessionUser update(long userId, MultipartFile file) {
        // 复用图床格式、大小和超时校验；不允许客户端直接提交任意头像地址。
        var image = images.upload(file);
        if (image.url().length() > 2048) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "图床返回的图片地址过长，请联系管理员");
        }
        if (!users.updateAvatar(userId, image.url())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "账号不存在或已被禁用，请重新登录");
        }
        return users.findById(userId)
                .filter(user -> user.status() == 0)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "账号不存在或已被禁用，请重新登录"))
                .sessionUser();
    }
}
