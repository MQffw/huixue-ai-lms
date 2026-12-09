package com.huixuetong.service;

import com.huixuetong.pojo.HxtLeave;
import com.huixuetong.pojo.dto.LeaveApplyRequest;

import java.util.List;
import java.util.Map;

/**
 * 请假：学生提交 + 教师两级审批
 */
public interface LeaveService {

    void apply(Integer studentId, LeaveApplyRequest request);

    List<HxtLeave> myLeaves(Integer studentId);

    /** 教师端详情：仅审批链路上的人可见 */
    Map<String, Object> detail(Integer leaveId);

    /** 学生端详情：仅本人可见 */
    Map<String, Object> myLeaveDetail(Integer studentId, Integer leaveId);

    /** 当前登录教师待审列表（班主任看一级，学工主管看二级） */
    List<HxtLeave> pendingForCurrentTeacher();

    List<HxtLeave> handledBy(Integer empId);

    /**
     * 审批
     *
     * @param action 1 通过 2 驳回
     */
    void approve(Integer leaveId, Integer empId, Integer action, String remark);
}
