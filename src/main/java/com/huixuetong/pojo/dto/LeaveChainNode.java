package com.huixuetong.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 请假审批链上的一个节点。
 * <p>
 * 用于前端画「流程图 + 审批过程」，审批链路上所有人都能看到同一份链路，
 * 从而知道「走到哪一步、谁在处理、下一步是谁」。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LeaveChainNode {

    /** 0=提交 1=班主任 2=学工主管 */
    private Integer level;

    /** 节点名称：提交申请 / 班主任审批 / 学工主管审批 */
    private String title;

    /** 处理人姓名（未分配时为角色占位，如「学工主管」） */
    private String approverName;

    /** 处理人工号（学生为学号） */
    private String approverNo;

    /** 处理人身份：学生 / 班主任 / 学工主管 */
    private String approverRole;

    /**
     * 节点状态，前端直接映射到 el-steps 的 status：
     * <ul>
     *   <li>done —— 已处理完（通过）</li>
     *   <li>current —— 当前待处理</li>
     *   <li>waiting —— 未开始</li>
     *   <li>rejected —— 已驳回</li>
     *   <li>skipped —— 本单无需此节点</li>
     * </ul>
     */
    private String status;

    /** 状态中文，如「待审批」「已通过」 */
    private String statusText;

    /** 处理时间（未完成为 null） */
    private LocalDateTime time;

    /** 处理意见 / 提交事由 */
    private String remark;
}
