package com.huixuetong.service;

import com.huixuetong.ai.schedule.SchedulePrecheck;
import com.huixuetong.pojo.dto.AutoPlanRequest;

import java.util.Map;

/**
 * 一键排课：体检 → 试排 → 落库。
 * <p>三段式，前两步都不写库。
 */
public interface SchedulePlanService {

    /** 只算利用率与可行性，不排课 */
    SchedulePrecheck check(AutoPlanRequest request);

    /** 试排，返回课表 + 指标 + 冲突清单，不写库 */
    Map<String, Object> preview(AutoPlanRequest request);

    /** 试排成功后才允许落库：清空该学期这些班的旧排课，再按周次展开写入 */
    Map<String, Object> apply(AutoPlanRequest request);
}
