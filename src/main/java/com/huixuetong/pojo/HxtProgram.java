package com.huixuetong.pojo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 培养方案
 * 对应表：hxt_program
 * <p>按「专业 + 年级」制定，不是按班；同专业同年级的多个班共用一个方案。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class HxtProgram {
    private Integer id;
    private String name;
    private String major;         // 专业
    private Integer grade;        // 年级（入学年）
    private Integer termCount;    // 学制学期数
    private BigDecimal totalCredit;
    private Integer status;       // 1启用 0停用
    private Integer version;      // 方案版本，修订时 +1
    private LocalDateTime createTime;

    /** 统计字段：已绑定班级数 */
    private Integer clazzCount;
    /** 统计字段：方案课程数 */
    private Integer courseCount;
}
