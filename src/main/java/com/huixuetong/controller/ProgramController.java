package com.huixuetong.controller;

import com.huixuetong.pojo.HxtProgram;
import com.huixuetong.pojo.HxtProgramCourse;
import com.huixuetong.pojo.PageResult;
import com.huixuetong.pojo.Result;
import com.huixuetong.security.annotation.RequiresRole;
import com.huixuetong.service.ProgramService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 培养方案：专业年级 → 方案 → 按学期挂课程。
 * 写操作只给 ADMIN；TEACHER 只读（排课页需要看方案课程）。
 */
@Tag(name = "培养方案", description = "方案维护、方案课程、班级绑定")
@Slf4j
@RestController
@RequestMapping("/programs")
@RequiredArgsConstructor
@RequiresRole(value = {"ADMIN", "TEACHER"}, description = "培养方案")
public class ProgramController {

    private final ProgramService programService;

    @Operation(summary = "方案分页查询")
    @GetMapping
    public Result page(@RequestParam(defaultValue = "1") int page,
                       @RequestParam(defaultValue = "10") int pageSize,
                       @RequestParam(required = false) String name,
                       @RequestParam(required = false) String major,
                       @RequestParam(required = false) Integer grade) {
        PageResult<HxtProgram> result = programService.page(name, major, grade, page, pageSize);
        return Result.success(result);
    }

    @Operation(summary = "方案下拉列表")
    @GetMapping("/list")
    public Result list() {
        return Result.success(programService.listAll());
    }

    @Operation(summary = "方案详情")
    @GetMapping("/{id}")
    public Result getById(@PathVariable Integer id) {
        HxtProgram program = programService.getById(id);
        return program != null ? Result.success(program) : Result.error(404, "方案不存在");
    }

    @Operation(summary = "新增方案")
    @PostMapping
    @RequiresRole(value = {"ADMIN"}, description = "新增培养方案")
    public Result add(@RequestBody HxtProgram program) {
        try {
            programService.add(program);
            return Result.success(program.getId());
        } catch (IllegalArgumentException e) {
            return Result.error(e.getMessage());
        }
    }

    @Operation(summary = "修改方案")
    @PutMapping
    @RequiresRole(value = {"ADMIN"}, description = "修改培养方案")
    public Result update(@RequestBody HxtProgram program) {
        try {
            programService.update(program);
            return Result.success();
        } catch (IllegalArgumentException e) {
            return Result.error(e.getMessage());
        }
    }

    @Operation(summary = "删除方案", description = "已被班级绑定的方案不允许删除")
    @DeleteMapping("/{id}")
    @RequiresRole(value = {"ADMIN"}, description = "删除培养方案")
    public Result delete(@PathVariable Integer id) {
        try {
            programService.delete(id);
            return Result.success();
        } catch (IllegalArgumentException e) {
            return Result.error(e.getMessage());
        }
    }

    @Operation(summary = "方案课程（按学期分组由前端处理）")
    @GetMapping("/{id}/courses")
    public Result courses(@PathVariable Integer id) {
        List<HxtProgramCourse> list = programService.courses(id);
        return Result.success(list);
    }

    @Operation(summary = "新增方案课程")
    @PostMapping("/{id}/courses")
    @RequiresRole(value = {"ADMIN"}, description = "维护方案课程")
    public Result addCourse(@PathVariable Integer id, @RequestBody HxtProgramCourse item) {
        try {
            programService.addCourse(id, item);
            return Result.success();
        } catch (IllegalArgumentException e) {
            return Result.error(e.getMessage());
        }
    }

    @Operation(summary = "修改方案课程")
    @PutMapping("/{id}/courses/{pcId}")
    @RequiresRole(value = {"ADMIN"}, description = "维护方案课程")
    public Result updateCourse(@PathVariable Integer id, @PathVariable Integer pcId,
                               @RequestBody HxtProgramCourse item) {
        item.setId(pcId);
        try {
            programService.updateCourse(item);
            return Result.success();
        } catch (IllegalArgumentException e) {
            return Result.error(e.getMessage());
        }
    }

    @Operation(summary = "移除方案课程")
    @DeleteMapping("/{id}/courses/{pcId}")
    @RequiresRole(value = {"ADMIN"}, description = "维护方案课程")
    public Result deleteCourse(@PathVariable Integer id, @PathVariable Integer pcId) {
        try {
            programService.deleteCourse(pcId);
            return Result.success();
        } catch (IllegalArgumentException e) {
            return Result.error(e.getMessage());
        }
    }
}
