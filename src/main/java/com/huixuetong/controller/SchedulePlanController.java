package com.huixuetong.controller;

import com.huixuetong.pojo.Result;
import com.huixuetong.pojo.dto.AutoPlanRequest;
import com.huixuetong.security.annotation.RequiresRole;
import com.huixuetong.service.SchedulePlanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 一键排课：体检 → 试排 → 落库，三段式，只有最后一步写库。
 * 排课权只在教务处（ADMIN）。
 */
@Tag(name = "一键排课", description = "资源体检、试排预览、确认落库")
@Slf4j
@RestController
@RequestMapping("/schedules/auto-plan")
@RequiredArgsConstructor
@RequiresRole(value = {"ADMIN"}, description = "一键排课")
public class SchedulePlanController {

    private final SchedulePlanService schedulePlanService;

    @Operation(summary = "资源体检", description = "只算利用率与可行性，不排课、不写库")
    @PostMapping("/check")
    public Result check(@RequestBody AutoPlanRequest request) {
        try {
            return Result.success(schedulePlanService.check(request));
        } catch (IllegalArgumentException e) {
            return Result.error(e.getMessage());
        }
    }

    @Operation(summary = "试排预览", description = "返回课表格子与指标，不写库")
    @PostMapping("/preview")
    public Result preview(@RequestBody AutoPlanRequest request) {
        try {
            return Result.success(schedulePlanService.preview(request));
        } catch (IllegalArgumentException e) {
            return Result.error(e.getMessage());
        }
    }

    @Operation(summary = "确认落库", description = "清空该学期这些班的旧排课，按周次展开写入")
    @PostMapping("/apply")
    public Result apply(@RequestBody AutoPlanRequest request) {
        try {
            return Result.success(schedulePlanService.apply(request));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return Result.error(e.getMessage());
        }
    }
}
