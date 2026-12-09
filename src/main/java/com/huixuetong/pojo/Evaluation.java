package com.huixuetong.pojo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 教学评价（hxt_evaluation）
 */
@Data
public class Evaluation {
    private Integer id;
    private Integer studentId;
    private Integer clazzId;
    private Integer courseId;
    private Integer teacherId;
    /** 1课程评价 2教师评价 */
    private Integer evalType;
    private String term;
    private Integer dim1;
    private Integer dim2;
    private Integer dim3;
    private Integer dim4;
    private Integer dim5;
    private String comment;
    private LocalDateTime createTime;

    // 展示字段
    private String courseName;
    private String teacherName;
    private String studentName;
}
