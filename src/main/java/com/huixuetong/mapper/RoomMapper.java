package com.huixuetong.mapper;

import com.huixuetong.pojo.HxtRoom;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface RoomMapper {

    @Select("""
        <script>
        SELECT * FROM hxt_room
        <where>
            <if test="keyword != null and keyword != ''">
                AND (code LIKE CONCAT('%', #{keyword}, '%') OR building LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            <if test="roomType != null">AND room_type = #{roomType}</if>
            <if test="status != null">AND status = #{status}</if>
        </where>
        ORDER BY code
        </script>
        """)
    List<HxtRoom> list(@Param("keyword") String keyword,
                       @Param("roomType") Integer roomType,
                       @Param("status") Integer status);

    @Select("SELECT * FROM hxt_room WHERE id = #{id}")
    HxtRoom getById(Integer id);

    @Select("SELECT * FROM hxt_room WHERE code = #{code}")
    HxtRoom getByCode(String code);

    @Select("SELECT COUNT(*) FROM hxt_room WHERE code = #{code} AND (#{excludeId} IS NULL OR id <> #{excludeId})")
    int countByCode(@Param("code") String code, @Param("excludeId") Integer excludeId);

    @Insert("INSERT INTO hxt_room (code, building, capacity, room_type, status, remark, create_time) " +
            "VALUES (#{code}, #{building}, #{capacity}, COALESCE(#{roomType}, 1), COALESCE(#{status}, 1), " +
            "#{remark}, NOW())")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(HxtRoom room);

    @Update("UPDATE hxt_room SET code = #{code}, building = #{building}, capacity = #{capacity}, " +
            "room_type = COALESCE(#{roomType}, 1), status = COALESCE(#{status}, 1), remark = #{remark} " +
            "WHERE id = #{id}")
    int update(HxtRoom room);

    @Delete("DELETE FROM hxt_room WHERE id = #{id}")
    int deleteById(Integer id);

    /** 该教室被多少条排课引用（删除前保护） */
    @Select("SELECT COUNT(*) FROM course_schedule WHERE room_id = #{id}")
    int countSchedules(Integer id);
}
