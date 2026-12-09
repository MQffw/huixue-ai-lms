package com.huixuetong.pojo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class Student {
    private Integer id; //ID
    private String name; //姓名
    private String no; //学号（登录账号）
    /** 入学年份（年级），如 2022 —— 与学号里的年份无关 */
    private Integer enrollYear;
    private Integer gender; //性别 , 1: 男 , 2 : 女
    private String phone; //手机号
    private Integer clazzId; //班级ID
    private LocalDateTime createTime; //创建时间
    private LocalDateTime updateTime; //修改时间

    private String clazzName;//班级名称

    // ===== 登录相关（不对外输出）=====
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password; // BCrypt 密文
    /** 1=下次登录必须修改密码 */
    @JsonIgnore
    private Integer mustChangePassword;
    /** 1启用 0禁用 */
    private Integer status;
    @JsonIgnore
    private Integer loginFailCount;
    @JsonIgnore
    private LocalDateTime lockedUntil;
}
