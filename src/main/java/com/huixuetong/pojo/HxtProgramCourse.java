package com.huixuetong.pojo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 培养方案课程
 * 对应表：hxt_program_course
 * <p>学期维度的落点：一门课排在第几学期、几学分、每周几个大节。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class HxtProgramCourse {
    private Integer id;
    private Integer programId;
    private Integer courseId;
    private Integer termNo;       // 建议修读学期 1..8
    private Integer courseType;   // 1必修 2选修 3实践
    private BigDecimal credit;
    private Integer hours;        // 总学时：排课时据此推断周数与单双周节次
    private LocalDateTime createTime;

    /** 连表字段 */
    private String courseName;
    private Integer subject;
    private Integer teacherId;
    private String teacherName;
}
