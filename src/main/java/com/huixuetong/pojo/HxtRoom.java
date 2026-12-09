package com.huixuetong.pojo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 教室主数据：排课的资源单位。
 * 对应表：hxt_room
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class HxtRoom {

    private Integer id;
    /** 教室编号，如 J10-101 */
    private String code;
    /** 楼栋/位置 */
    private String building;
    /** 座位数 */
    private Integer capacity;
    /** 1普通 2机房 3实验室 4阶梯 */
    private Integer roomType;
    /** 1可用 0停用 */
    private Integer status;
    private String remark;
    private LocalDateTime createTime;

    public String typeLabel() {
        if (roomType == null) {
            return "普通";
        }
        return switch (roomType) {
            case 2 -> "机房";
            case 3 -> "实验室";
            case 4 -> "阶梯";
            default -> "普通";
        };
    }
}
