package top.jinhaze.agent.user.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import top.jinhaze.agent.user.entity.User;
import top.jinhaze.agent.user.model.UserAccount;
import top.jinhaze.agent.user.model.UserStatus;

@Mapper
public interface UserMapper extends BaseMapper<User> {

    default Optional<UserAccount> findByEmail(String email) {
        return Optional.ofNullable(selectOne(
                new LambdaQueryWrapper<User>().eq(User::getEmail, email))).map(User::toAccount);
    }

    default Optional<UserAccount> findById(long id) {
        return Optional.ofNullable(selectById(id)).map(User::toAccount);
    }

    default List<UserAccount> listAll() {
        return selectList(new LambdaQueryWrapper<User>().orderByAsc(User::getId))
                .stream().map(User::toAccount).toList();
    }

    /**
     * 一次 UPDATE 同时更新名字与头像；avatarUrl 为 null 时保留原头像。
     * 相比拆成两条语句，省一次数据库往返且两条字段的更新是原子的。
     */
    default boolean updateProfile(long id, String username, String avatarUrl) {
        return update(null, new LambdaUpdateWrapper<User>()
                .set(User::getUsername, username)
                .set(avatarUrl != null, User::getAvatarUrl, avatarUrl)
                .eq(User::getId, id)
                .eq(User::getStatus, UserStatus.ACTIVE.code())) == 1;
    }

    default boolean updatePassword(long id, String passwordHash) {
        return update(null, new LambdaUpdateWrapper<User>()
                .set(User::getPasswordHash, passwordHash)
                .eq(User::getId, id)) == 1;
    }

    default UserAccount create(String username, String email, String passwordHash, int role) {
        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(passwordHash);
        user.setRole(role);
        // status 显式写入，与表默认值（正常状态）一致；avatar_url 保持 null（表默认 null）。
        // insert 后主键回填到实体，直接构造返回值，省去一次 findById 回查。
        user.setStatus(UserStatus.ACTIVE.code());
        insert(user);
        return user.toAccount();
    }
}
