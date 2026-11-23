package top.jinhaze.agent.user.mapper;

import java.util.Optional;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import top.jinhaze.agent.user.entity.User;
import top.jinhaze.agent.user.model.UserAccount;

@Mapper
public interface UserMapper extends BaseMapper<User> {

    default Optional<UserAccount> findByEmail(String email) {
        return Optional.ofNullable(selectOne(
                new LambdaQueryWrapper<User>().eq(User::getEmail, email))).map(User::toAccount);
    }

    default Optional<UserAccount> findById(long id) {
        return Optional.ofNullable(selectById(id)).map(User::toAccount);
    }

    default boolean updateUsername(long id, String username) {
        return update(null, new LambdaUpdateWrapper<User>()
                .set(User::getUsername, username)
                .eq(User::getId, id)
                .eq(User::getStatus, 0)) == 1;
    }

    default boolean updateAvatar(long id, String avatarUrl) {
        return update(null, new LambdaUpdateWrapper<User>()
                .set(User::getAvatarUrl, avatarUrl)
                .eq(User::getId, id)
                .eq(User::getStatus, 0)) == 1;
    }

    default UserAccount create(String username, String email, String passwordHash, int role) {
        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(passwordHash);
        user.setRole(role);
        insert(user);
        return findById(user.getId()).orElseThrow();
    }
}
