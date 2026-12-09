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
public class Emp {
    
    private Integer id;
    /** 工号（10 位数字，1 开头；登录账号） */
    private String empNo;
    
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;
    /** 1=下次登录必须修改密码（管理员重置后置 1） */
    @JsonIgnore
    private Integer mustChangePassword;
    
    private String name;
    private Integer gender;

    // 手机号原样返回给前端（内部管理后台，编辑时直接回显完整号码）
    private String phone;

    private Integer job;
    /** ADMIN / TEACHER */
    private String role;
    /** 1启用 0禁用 */
    private Integer status;
    /** 连续登录失败次数（不对外输出） */
    @JsonIgnore
    private Integer loginFailCount;
    /** 锁定截止时间（不对外输出） */
    @JsonIgnore
    private LocalDateTime lockedUntil;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
