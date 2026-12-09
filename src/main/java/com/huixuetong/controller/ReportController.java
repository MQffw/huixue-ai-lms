package com.huixuetong.controller;

import com.huixuetong.security.annotation.RequiresRole;

import com.huixuetong.pojo.ClazzCountOption;
import com.huixuetong.pojo.JobOption;
import com.huixuetong.pojo.PageResult;
import com.huixuetong.pojo.Result;
import com.huixuetong.service.EmpLogService;
import com.huixuetong.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RequestMapping("/report")
@RestController
@Tag(name = "报表统计", description = "员工、学员数据统计与操作日志接口")
@RequiresRole(value = {"ADMIN"}, description = "数据统计")
public class ReportController {

    @Autowired
    private ReportService reportService;

    @Autowired
    private EmpLogService empLogService;

    //统计员工职位人数
    @Operation(summary = "统计员工职位人数")
    @GetMapping("/empJobData")
    public Result getEmpJobData(){
        log.info("统计员工职位人数");
        JobOption jobOption = reportService.getEmpJobData();
        return Result.success(jobOption);
    }

    //统计班级人数
    @Operation(summary = "统计班级人数")
    @GetMapping("/studentCountData")
    public Result getStudentCountData(){
        log.info("统计班级人数");
        ClazzCountOption countOption = reportService.getStudentCountData();
        return Result.success(countOption);
    }

    //操作日志分页查询
    @Operation(summary = "操作日志分页查询")
    @GetMapping("/log/page")
    public Result getLogPage(
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer pageSize) {
        log.info("操作日志分页查询：page={}, pageSize={}", page, pageSize);
        PageResult pageResult = empLogService.page(page, pageSize);
        return Result.success(pageResult);
    }
}