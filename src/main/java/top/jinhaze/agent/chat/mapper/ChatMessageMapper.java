package top.jinhaze.agent.chat.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import top.jinhaze.agent.chat.entity.ChatMessage;

@Mapper
public interface ChatMessageMapper extends BaseMapper<ChatMessage> {

    /**
     * 返回指定对话当前最大的消息序号，空对话返回 0。
     */
    @Select("SELECT COALESCE(MAX(seq_no), 0) FROM chat_message WHERE conversation_id = #{conversationId}")
    int maxSeqNo(@Param("conversationId") long conversationId);
}
