package com.huixuetong.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 登录用户信息（返回给前端，不含密码）
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LoginUser {
    private Integer id;
    /** teacher / student */
    private String type;
    /** ADMIN / TEACHER / STUDENT */
    private String role;
    private String name;
    /** 工号或学号 */
    private String username;
    /** 是否必须先修改密码（管理员重置后为 true） */
    private Boolean mustChangePassword;
}
