package com.huixuetong.mapper;

import com.huixuetong.pojo.HxtLeave;
import org.apache.ibatis.annotations.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 请假单 + 审批流水
 */
@Mapper
public interface LeaveMapper {

    String BASE_SELECT = """
        SELECT l.*, s.name AS student_name, s.no AS student_no, s.clazz_id AS clazz_id,
               c.name AS clazz_name, e.name AS current_approver_name
        FROM hxt_leave l
        LEFT JOIN student s ON l.student_id = s.id
        LEFT JOIN clazz c ON s.clazz_id = c.id
        LEFT JOIN emp e ON l.approver_emp_id = e.id
        """;

    @Insert("""
        INSERT INTO hxt_leave (student_id, leave_type, start_time, end_time, total_days, reason,
                               status, current_level, approver_emp_id, create_time)
        VALUES (#{studentId}, #{leaveType}, #{startTime}, #{endTime}, #{totalDays}, #{reason},
                0, #{currentLevel}, #{approverEmpId}, NOW())
        """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(HxtLeave leave);

    @Select(BASE_SELECT + " WHERE l.id = #{id}")
    HxtLeave findById(@Param("id") Integer id);

    @Select(BASE_SELECT + " WHERE l.student_id = #{studentId} ORDER BY l.id DESC")
    List<HxtLeave> findByStudent(@Param("studentId") Integer studentId);

    /** 班主任待审：本班学生 + 一级 + 待审 */
    @Select(BASE_SELECT + """
         WHERE l.status = 0 AND l.current_level = 1
           AND s.clazz_id IN (SELECT id FROM clazz WHERE master_id = #{empId})
         ORDER BY l.id DESC
        """)
    List<HxtLeave> findPendingForMaster(@Param("empId") Integer empId);

    /** 学工主管待审：二级 + 待审 */
    @Select(BASE_SELECT + " WHERE l.status = 0 AND l.current_level = 2 ORDER BY l.id DESC")
    List<HxtLeave> findPendingForSupervisor();

    /** 我审批过的 */
    @Select(BASE_SELECT + """
         WHERE l.id IN (SELECT leave_id FROM hxt_leave_approval WHERE approver_emp_id = #{empId})
         ORDER BY l.id DESC
        """)
    List<HxtLeave> findHandledBy(@Param("empId") Integer empId);

    @Update("""
        UPDATE hxt_leave
        SET status = #{status}, current_level = #{currentLevel},
            approver_emp_id = #{approverEmpId}, approve_time = #{approveTime},
            approve_remark = #{approveRemark}
        WHERE id = #{id}
        """)
    int updateStatus(@Param("id") Integer id,
                     @Param("status") Integer status,
                     @Param("currentLevel") Integer currentLevel,
                     @Param("approverEmpId") Integer approverEmpId,
                     @Param("approveTime") LocalDateTime approveTime,
                     @Param("approveRemark") String approveRemark);

    @Insert("""
        INSERT INTO hxt_leave_approval (leave_id, level, approver_emp_id, action, remark, approve_time)
        VALUES (#{leaveId}, #{level}, #{approverEmpId}, #{action}, #{remark}, NOW())
        """)
    int insertApproval(@Param("leaveId") Integer leaveId,
                       @Param("level") Integer level,
                       @Param("approverEmpId") Integer approverEmpId,
                       @Param("action") Integer action,
                       @Param("remark") String remark);

    @Select("""
        SELECT a.id, a.leave_id AS leaveId, a.level, a.action, a.remark,
               a.approve_time AS approveTime, a.approver_emp_id AS approverEmpId,
               e.name AS approverName, e.emp_no AS approverNo
        FROM hxt_leave_approval a
        LEFT JOIN emp e ON a.approver_emp_id = e.id
        WHERE a.leave_id = #{leaveId}
        ORDER BY a.id
        """)
    List<Map<String, Object>> findApprovals(@Param("leaveId") Integer leaveId);

    /** 二级审批人：学工主管（emp.job = 3），取入职/建号最早的一位作为默认展示 */
    @Select("""
        SELECT id, emp_no AS empNo, name
        FROM emp
        WHERE job = 3 AND (status IS NULL OR status = 1)
        ORDER BY id
        LIMIT 1
        """)
    Map<String, Object> findSupervisor();

    /** 该员工是否在这张单的审批链上（参与过审批） */
    @Select("SELECT COUNT(*) FROM hxt_leave_approval WHERE leave_id = #{leaveId} AND approver_emp_id = #{empId}")
    int countApprovalBy(@Param("leaveId") Integer leaveId, @Param("empId") Integer empId);

    /** 某级别的审批记录（取最新一条） */
    @Select("""
        SELECT a.id, a.level, a.action, a.remark, a.approve_time AS approveTime,
               a.approver_emp_id AS approverEmpId, e.name AS approverName, e.emp_no AS approverNo
        FROM hxt_leave_approval a
        LEFT JOIN emp e ON a.approver_emp_id = e.id
        WHERE a.leave_id = #{leaveId} AND a.level = #{level}
        ORDER BY a.id DESC
        LIMIT 1
        """)
    Map<String, Object> findApprovalByLevel(@Param("leaveId") Integer leaveId, @Param("level") Integer level);
}
