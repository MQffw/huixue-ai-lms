package com.huixuetong.controller;

import com.huixuetong.mapper.TermMapper;
import com.huixuetong.pojo.HxtTerm;
import com.huixuetong.pojo.Result;
import com.huixuetong.security.annotation.RequiresRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学期字典（只读）：排课、课表、方案都按学期切分。
 */
@Tag(name = "学期", description = "学期列表与当前学期")
@RestController
@RequestMapping("/terms")
@RequiredArgsConstructor
@RequiresRole(value = {"ADMIN", "TEACHER", "STUDENT"}, description = "学期字典")
public class TermController {

    private final TermMapper termMapper;

    @Operation(summary = "学期列表")
    @GetMapping
    public Result list() {
        return Result.success(termMapper.findAll());
    }

    @Operation(summary = "当前学期")
    @GetMapping("/current")
    public Result current() {
        HxtTerm term = termMapper.findCurrent();
        return term == null ? Result.error("尚未维护学期数据") : Result.success(term);
    }
}
