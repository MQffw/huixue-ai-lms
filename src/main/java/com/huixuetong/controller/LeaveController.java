package com.huixuetong.controller;

import com.huixuetong.pojo.Result;
import com.huixuetong.security.annotation.RequiresRole;
import com.huixuetong.service.LeaveService;
import com.huixuetong.utils.CurrentHolder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 请假审批（教师端）
 */
@Tag(name = "请假审批", description = "班主任一级审批、学工主管二级审批")
@Slf4j
@RestController
@RequestMapping("/leaves")
@RequiredArgsConstructor
@RequiresRole(value = {"TEACHER"}, description = "请假审批")
public class LeaveController {

    private final LeaveService leaveService;

    @Operation(summary = "待我审批的请假")
    @GetMapping("/pending")
    public Result pending() {
        return Result.success(leaveService.pendingForCurrentTeacher());
    }

    @Operation(summary = "我审批过的请假")
    @GetMapping("/handled")
    public Result handled() {
        return Result.success(leaveService.handledBy(CurrentHolder.getId()));
    }

    @Operation(summary = "请假详情（含审批流水）")
    @GetMapping("/{id}")
    public Result detail(@PathVariable Integer id) {
        return Result.success(leaveService.detail(id));
    }

    @Operation(summary = "审批（1 通过 / 2 驳回）")
    @PostMapping("/{id}/approve")
    public Result approve(@PathVariable Integer id, @RequestBody Map<String, Object> body) {
        Integer action = body.get("action") instanceof Number n ? n.intValue() : null;
        String remark = body.get("remark") == null ? null : String.valueOf(body.get("remark"));
        leaveService.approve(id, CurrentHolder.getId(), action, remark);
        return Result.success();
    }
}
