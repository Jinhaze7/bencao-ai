package top.jinhaze.agent.chat.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
import top.jinhaze.agent.chat.entity.ChatConversation;

@Mapper
public interface ChatConversationMapper extends BaseMapper<ChatConversation> {

    /**
     * 保存一轮问答时更新对话活动时间；仅在首轮（expectedSeq == 0）时写入标题，否则保留原标题。
     */
    @Update("""
            UPDATE chat_conversation
            SET title = CASE WHEN #{expectedSeq} = 0 THEN #{title} ELSE title END,
                updated_at = CURRENT_TIMESTAMP(3)
            WHERE id = #{id} AND user_id = #{userId}
            """)
    int touchTitle(@Param("id") long id, @Param("userId") long userId,
            @Param("expectedSeq") int expectedSeq, @Param("title") String title);

    /**
     * 条件更新标题，避免覆盖已经改变过的标题；不改变对话的最近活动时间。
     */
    @Update("""
            UPDATE chat_conversation
            SET title = #{title}, updated_at = updated_at
            WHERE id = #{id} AND user_id = #{userId} AND title = #{expectedTitle}
            """)
    int updateTitleIfMatches(@Param("id") long id, @Param("userId") long userId,
            @Param("expectedTitle") String expectedTitle, @Param("title") String title);

    /**
     * 用户主动重命名对话；不改变最近活动时间。
     */
    @Update("""
            UPDATE chat_conversation
            SET title = #{title}, updated_at = updated_at
            WHERE id = #{id} AND user_id = #{userId}
            """)
    int rename(@Param("id") long id, @Param("userId") long userId, @Param("title") String title);

    /**
     * 仅刷新对话的最近活动时间（用于重新生成回答等不新增轮次的操作）。
     */
    @Update("""
            UPDATE chat_conversation
            SET updated_at = CURRENT_TIMESTAMP(3)
            WHERE id = #{id} AND user_id = #{userId}
            """)
    int touchActivity(@Param("id") long id, @Param("userId") long userId);
}
