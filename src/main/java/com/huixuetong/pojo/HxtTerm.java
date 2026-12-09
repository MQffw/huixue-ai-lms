package com.huixuetong.pojo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 学期
 * 对应表：hxt_term
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class HxtTerm {
    private Integer id;
    private String name;        // 2025-2026-1
    private LocalDate beginDate;
    private LocalDate endDate;
    private Integer weeks;      // 教学周数
    private Integer isCurrent;  // 1=当前学期
    private LocalDateTime createTime;
}
