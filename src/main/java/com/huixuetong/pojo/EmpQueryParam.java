package com.huixuetong.pojo;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 员工查询参数
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class EmpQueryParam extends PageQueryParam {

    private String name;
    private Integer gender;
}
