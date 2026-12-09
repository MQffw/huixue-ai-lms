package com.huixuetong.mapper;

import com.huixuetong.pojo.HxtMessage;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface MessageMapper {

    @Insert("""
        INSERT INTO hxt_message (receiver_id, receiver_type, title, content, is_read, create_time)
        VALUES (#{receiverId}, #{receiverType}, #{title}, #{content}, 0, NOW())
        """)
    int insert(HxtMessage message);

    @Select("""
        SELECT id, receiver_id, receiver_type, title, content, is_read, create_time
        FROM hxt_message
        WHERE receiver_id = #{receiverId} AND receiver_type = #{receiverType}
        ORDER BY id DESC
        LIMIT 100
        """)
    List<HxtMessage> findByReceiver(@Param("receiverId") Integer receiverId,
                                    @Param("receiverType") Integer receiverType);

    @Select("SELECT COUNT(*) FROM hxt_message WHERE receiver_id = #{receiverId} AND receiver_type = #{receiverType} AND is_read = 0")
    int countUnread(@Param("receiverId") Integer receiverId, @Param("receiverType") Integer receiverType);

    @Update("UPDATE hxt_message SET is_read = 1 WHERE id = #{id}")
    int markRead(@Param("id") Integer id);

    @Update("""
        UPDATE hxt_message SET is_read = 1
        WHERE receiver_id = #{receiverId} AND receiver_type = #{receiverType} AND is_read = 0
        """)
    int markAllRead(@Param("receiverId") Integer receiverId, @Param("receiverType") Integer receiverType);
}
