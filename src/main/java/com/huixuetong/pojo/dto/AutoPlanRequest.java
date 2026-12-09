package com.huixuetong.pojo.dto;

import lombok.Data;

import java.util.List;

/**
 * 一键排课请求。
 * <p>约束全部由调用方给出：禁排时段、课程时间要求、安全线；算法不内置任何教学偏好。
 */
@Data
public class AutoPlanRequest {

    /** 目标学期 id，不传则取当前学期 */
    private Integer termId;

    /** 参与排课的班级 */
    private List<Integer> clazzIds;

    /** 参与排课的教室 id；不传则用全部「可用」教室 */
    private List<Integer> roomIds;

    /** 兼容旧调用：只给数量时按顺序取前 N 间可用教室 */
    private Integer roomCount;

    /** true=按培养方案自动装配教学计划（必修课）；false=由前端直接传 items */
    private Boolean fromProgram = true;

    /** 前端直传的教学计划（fromProgram=false 时使用） */
    private List<PlanItem> items;

    /** 饱和度安全线，默认 0.9，超过则拒绝开排 */
    private Double maxOccupancy;

    /** 禁排时段，如周五下午 */
    private List<Ban> bans;

    /** 课程时间要求，如体育只能上午 */
    private List<CourseRule> courseRules;

    private Integer daysPerWeek = 5;
    private Integer slotsPerDay = 4;

    /** 只排第几周到第几周，默认 = 学期全部教学周 */
    private Integer weekFrom;
    private Integer weekTo;

    @Data
    public static class Ban {
        /** 0=周一 */
        private Integer day;
        /** ALL / MORNING / AFTERNOON */
        private String half;
    }

    @Data
    public static class CourseRule {
        private Integer courseId;
        /** ANY / MORNING / AFTERNOON */
        private String timePreference;
    }

    /** 直传教学计划项 */
    @Data
    public static class PlanItem {
        private Integer clazzId;
        private Integer courseId;
        private String courseName;
        private Integer teacherId;
        private Integer weeklySessions;
        private Integer lengthSlots = 1;
        private String timePreference = "ANY";
    }
}
