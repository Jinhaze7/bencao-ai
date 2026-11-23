package top.jinhaze.agent.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import top.jinhaze.agent.user.model.UserAccount;

/**
 * user 表对应的 MyBatis-Plus 实体，仅承载数据库字段映射。
 * 领域对象仍由 {@link UserAccount} 承载，通过 {@link #toAccount()} 转换。
 */
@TableName("`user`")
@Data
public class User {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String username;
    private String email;
    private String passwordHash;
    private Integer role;
    private Integer status;
    private String avatarUrl;

    public UserAccount toAccount() {
        return new UserAccount(id, username, email, passwordHash, role, status, avatarUrl);
    }

}
