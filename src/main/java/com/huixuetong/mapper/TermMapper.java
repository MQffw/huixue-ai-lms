package com.huixuetong.mapper;

import com.huixuetong.pojo.HxtTerm;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface TermMapper {

    @Select("SELECT id, name, begin_date, end_date, weeks, is_current, create_time FROM hxt_term ORDER BY begin_date DESC")
    List<HxtTerm> findAll();

    @Select("SELECT id, name, begin_date, end_date, weeks, is_current, create_time FROM hxt_term WHERE id = #{id}")
    HxtTerm getById(Integer id);

    /** 当前学期：优先 is_current=1，否则取日期包含今天的，再否则取最新一条 */
    @Select("""
        SELECT id, name, begin_date, end_date, weeks, is_current, create_time FROM hxt_term
        ORDER BY is_current DESC, (CURDATE() BETWEEN begin_date AND end_date) DESC, begin_date DESC
        LIMIT 1
        """)
    HxtTerm findCurrent();
}
