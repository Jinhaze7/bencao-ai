package top.jinhaze.agent.chat.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * chat_message 表对应的 MyBatis-Plus 实体。
 */
@TableName("chat_message")
@Data
public class ChatMessage {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long conversationId;
    private Integer seqNo;
    private String role;
    private String content;
    private String citations;
    private LocalDateTime createdAt;
}
