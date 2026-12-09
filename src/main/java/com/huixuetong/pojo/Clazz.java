package com.huixuetong.pojo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class Clazz {
    private Integer id; //ID
    private String name; //班级名称
    private String room; //班级教室（文本，兼容旧数据）
    private Integer roomId; //固定教室
    private LocalDate beginDate; //开课时间
    private LocalDate endDate; //结课时间
    private Integer masterId; //班主任
    private Integer subject; //学科
    private Integer programId; //所属培养方案
    private Integer currentTermNo; //当前读到第几学期
    private LocalDateTime createTime; //创建时间
    private LocalDateTime updateTime; //修改时间

    private String masterName; //班主任姓名
    private String roomName; //固定教室编号
    private String programName; //培养方案名称
    private String status; //班级状态 - 未开班 , 在读 , 已结课
}
