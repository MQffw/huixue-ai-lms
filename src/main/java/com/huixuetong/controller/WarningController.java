package com.huixuetong.controller;

import com.huixuetong.ai.warning.WarningScanService;
import com.huixuetong.exception.ForbiddenException;
import com.huixuetong.mapper.WarningMapper;
import com.huixuetong.pojo.HxtWarning;
import com.huixuetong.pojo.Result;
import com.huixuetong.security.annotation.RequiresRole;
import com.huixuetong.security.scope.ScopeHelper;
import com.huixuetong.utils.CurrentHolder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 学业预警（教师/管理员端）：手动扫描、查看、处理。
 * 学生本人预警走 /me/warnings。
 */
@Tag(name = "学业预警", description = "规则扫描 + 教师处理")
@Slf4j
@RestController
@RequestMapping("/warnings")
@RequiredArgsConstructor
@RequiresRole(value = {"ADMIN", "TEACHER"}, description = "学业预警")
public class WarningController {

    private final WarningMapper warningMapper;
    private final WarningScanService scanService;
    private final ScopeHelper scopeHelper;

    @Operation(summary = "手动扫描", description = "立即按规则扫描全量学生并生成预警")
    @PostMapping("/scan")
    public Result scan() {
        int n = scanService.scanAll();
        log.info("手动学业预警扫描，新增 {} 条，操作人 uid={}", n, CurrentHolder.getId());
        return Result.success(Map.of("created", n));
    }

    @Operation(summary = "预警列表", description = "管理员全量；教师只看自己班级")
    @GetMapping
    public Result list(@RequestParam(required = false) Integer status) {
        List<Integer> clazzIds = scopeHelper.visibleClazzIds();
        if (clazzIds != null && clazzIds.isEmpty()) clazzIds = List.of(-1);
        return Result.success(warningMapper.findPage(clazzIds, status));
    }

    @Operation(summary = "预警详情")
    @GetMapping("/{id}")
    public Result detail(@PathVariable Integer id) {
        HxtWarning w = warningMapper.findById(id);
        if (w == null) return Result.error(404, "预警不存在");
        checkVisible(w);
        return Result.success(w);
    }

    @Operation(summary = "处理预警", description = "status 1已处理 2已忽略")
    @PostMapping("/{id}/handle")
    public Result handle(@PathVariable Integer id, @RequestBody Map<String, Object> body) {
        HxtWarning w = warningMapper.findById(id);
        if (w == null) return Result.error(404, "预警不存在");
        checkVisible(w);
        if (w.getStatus() != null && w.getStatus() != 0) {
            return Result.error("该预警已处理");
        }
        Integer status = body.get("status") instanceof Number n ? n.intValue() : null;
        if (status == null || (status != 1 && status != 2)) {
            return Result.error("status 只能是 1 已处理 或 2 已忽略");
        }
        String remark = body.get("remark") == null ? null : String.valueOf(body.get("remark"));
        warningMapper.handle(id, status, CurrentHolder.getId(), remark);
        log.info("处理预警: id={}, status={}, uid={}", id, status, CurrentHolder.getId());
        return Result.success();
    }

    private void checkVisible(HxtWarning w) {
        if (!scopeHelper.canSeeStudent(w.getStudentId())) {
            throw new ForbiddenException("该预警不在你的负责范围内");
        }
    }
}
