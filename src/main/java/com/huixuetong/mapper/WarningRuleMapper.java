package com.huixuetong.mapper;

import com.huixuetong.pojo.HxtWarningRule;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface WarningRuleMapper {

    @Select("SELECT id, rule_code, rule_name, metric, operator, threshold, level, enabled, create_time " +
            "FROM hxt_warning_rule WHERE enabled = 1 ORDER BY id")
    List<HxtWarningRule> listEnabled();
}
