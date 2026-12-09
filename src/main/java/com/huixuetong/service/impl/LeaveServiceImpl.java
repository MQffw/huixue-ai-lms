package com.huixuetong.service.impl;

import com.huixuetong.mapper.ClazzMapper;
import com.huixuetong.mapper.EmpMapper;
import com.huixuetong.mapper.LeaveMapper;
import com.huixuetong.mapper.StudentMapper;
import com.huixuetong.pojo.Clazz;
import com.huixuetong.pojo.Emp;
import com.huixuetong.pojo.HxtLeave;
import com.huixuetong.pojo.Student;
import com.huixuetong.pojo.dto.LeaveApplyRequest;
import com.huixuetong.pojo.dto.LeaveChainNode;
import com.huixuetong.service.LeaveService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 两级请假审批
 * <p>
 * ≤3 天：班主任一级终审；>3 天：班主任通过后转学工主管（emp.job=3）二级终审。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LeaveServiceImpl implements LeaveService {

    /** 超过该天数需要二级审批 */
    private static final int TWO_LEVEL_DAYS = 3;
    /** 学工主管职务编号（emp.job） */
    private static final int JOB_SUPERVISOR = 3;

    private final LeaveMapper leaveMapper;
    private final StudentMapper studentMapper;
    private final ClazzMapper clazzMapper;
    private final EmpMapper empMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void apply(Integer studentId, LeaveApplyRequest req) {
        if (req.getLeaveType() == null || req.getStartTime() == null || req.getEndTime() == null) {
            throw new IllegalArgumentException("请填写请假类型与起止时间");
        }
        if (req.getReason() == null || req.getReason().trim().isEmpty()) {
            throw new IllegalArgumentException("请填写请假事由");
        }
        if (!req.getEndTime().isAfter(req.getStartTime())) {
            throw new IllegalArgumentException("结束时间必须晚于开始时间");
        }

        Student student = studentMapper.getById(studentId);
        if (student == null || student.getClazzId() == null) {
            throw new IllegalArgumentException("当前账号未分配班级，无法提交请假");
        }

        long days = ChronoUnit.DAYS.between(req.getStartTime().toLocalDate(), req.getEndTime().toLocalDate()) + 1;
        BigDecimal totalDays = BigDecimal.valueOf(Math.max(days, 1));

        Clazz clazz = clazzMapper.getById(student.getClazzId());
        Integer masterId = clazz == null ? null : clazz.getMasterId();

        HxtLeave leave = new HxtLeave();
        leave.setStudentId(studentId);
        leave.setLeaveType(req.getLeaveType());
        leave.setStartTime(req.getStartTime());
        leave.setEndTime(req.getEndTime());
        leave.setTotalDays(totalDays);
        leave.setReason(req.getReason().trim());
        // 没有班主任的班级直接进二级审批
        leave.setCurrentLevel(masterId == null ? 2 : 1);
        leave.setApproverEmpId(masterId);
        leaveMapper.insert(leave);

        log.info("请假提交: leaveId={}, studentId={}, days={}, level={}",
                leave.getId(), studentId, totalDays, leave.getCurrentLevel());
    }

    @Override
    public List<HxtLeave> myLeaves(Integer studentId) {
        List<HxtLeave> list = leaveMapper.findByStudent(studentId);
        list.forEach(this::fillStatusText);
        return list;
    }

    @Override
    public Map<String, Object> detail(Integer leaveId) {
        HxtLeave leave = requireLeave(leaveId);
        Integer empId = com.huixuetong.utils.CurrentHolder.getId();
        checkViewPermission(leave, empId);
        return buildDetail(leave, empId);
    }

    @Override
    public Map<String, Object> myLeaveDetail(Integer studentId, Integer leaveId) {
        HxtLeave leave = requireLeave(leaveId);
        if (!studentId.equals(leave.getStudentId())) {
            throw new com.huixuetong.exception.ForbiddenException("只能查看本人提交的请假");
        }
        return buildDetail(leave, null);
    }

    private HxtLeave requireLeave(Integer leaveId) {
        HxtLeave leave = leaveMapper.findById(leaveId);
        if (leave == null) {
            throw new IllegalArgumentException("请假单不存在");
        }
        fillStatusText(leave);
        return leave;
    }

    /**
     * 详情权限：审批链路上的人都可看（班主任、学工主管、参与过审批的人），ADMIN 全量。
     * 不在链路上的人看到的是 403，避免教师之间互相窥探。
     */
    private void checkViewPermission(HxtLeave leave, Integer empId) {
        String role = com.huixuetong.utils.CurrentHolder.getRole();
        if ("ADMIN".equals(role)) return;
        if (isMaster(leave, empId)) return;
        if (isSupervisor(empId)) return;
        if (leaveMapper.countApprovalBy(leave.getId(), empId) > 0) return;
        throw new com.huixuetong.exception.ForbiddenException("你不在该请假的审批链路上，无权查看");
    }

    private Map<String, Object> buildDetail(HxtLeave leave, Integer viewerEmpId) {
        List<Map<String, Object>> approvals = leaveMapper.findApprovals(leave.getId());
        List<LeaveChainNode> chain = buildChain(leave);

        Map<String, Object> result = new HashMap<>();
        result.put("leave", leave);
        result.put("chain", chain);
        result.put("approvals", approvals);
        result.put("currentNode", currentNodeText(leave));
        result.put("canApprove", viewerEmpId != null && canApprove(leave, viewerEmpId));
        result.put("finished", leave.getStatus() != null && leave.getStatus() != 0);
        return result;
    }

    /** 当前所处节点（一句话给前端顶部展示） */
    private String currentNodeText(HxtLeave leave) {
        int status = leave.getStatus() == null ? 0 : leave.getStatus();
        if (status == 1) return "审批完成，已放行";
        if (status == 2) return "审批已驳回";
        int level = leave.getCurrentLevel() == null ? 1 : leave.getCurrentLevel();
        if (level == 2) {
            Map<String, Object> sup = leaveMapper.findSupervisor();
            String name = sup == null ? "学工主管" : String.valueOf(sup.get("name"));
            return "待学工主管（" + name + "）审批";
        }
        return "待班主任审批";
    }

    private boolean canApprove(HxtLeave leave, Integer empId) {
        if (leave.getStatus() == null || leave.getStatus() != 0) return false;
        int level = leave.getCurrentLevel() == null ? 1 : leave.getCurrentLevel();
        if (level == 1) return isMaster(leave, empId);
        return isSupervisor(empId);
    }

    /**
     * 构建可视化审批链：提交 → 班主任 → 学工主管。
     * 每个节点带状态（done/current/waiting/rejected/skipped）、处理人、时间、意见，
     * 链路上任何人打开详情看到的都是同一份。
     */
    private List<LeaveChainNode> buildChain(HxtLeave leave) {
        List<LeaveChainNode> chain = new ArrayList<>();

        int status = leave.getStatus() == null ? 0 : leave.getStatus();
        int curLevel = leave.getCurrentLevel() == null ? 0 : leave.getCurrentLevel();

        // ---- 节点 0：提交 ----
        chain.add(new LeaveChainNode(0, "提交申请",
                leave.getStudentName(), leave.getStudentNo(), "学生",
                "done", "已提交", leave.getCreateTime(), leave.getReason()));

        // ---- 班级与班主任 ----
        Clazz clazz = leave.getClazzId() == null ? null : clazzMapper.getById(leave.getClazzId());
        Integer masterId = clazz == null ? null : clazz.getMasterId();
        Emp master = masterId == null ? null : empMapper.getById(masterId);

        Map<String, Object> a1 = leaveMapper.findApprovalByLevel(leave.getId(), 1);
        Map<String, Object> a2 = leaveMapper.findApprovalByLevel(leave.getId(), 2);

        // 是否需要二级：超过 3 天、已进入二级、或二级已产生记录
        boolean needSecond = (leave.getTotalDays() != null
                    && leave.getTotalDays().compareTo(BigDecimal.valueOf(TWO_LEVEL_DAYS)) > 0)
                || curLevel == 2 || a2 != null;

        // ---- 节点 1：班主任 ----
        LeaveChainNode n1 = new LeaveChainNode();
        n1.setLevel(1);
        n1.setTitle("班主任审批");
        n1.setApproverRole("班主任");
        if (master == null) {
            n1.setApproverName("（未设置班主任）");
            n1.setStatus("skipped");
            n1.setStatusText("无班主任，自动跳过");
        } else {
            n1.setApproverName(master.getName());
            n1.setApproverNo(master.getEmpNo());
            if (a1 != null) {
                boolean pass = num(a1.get("action")) == 1;
                n1.setStatus(pass ? "done" : "rejected");
                n1.setStatusText(pass ? "已通过" : "已驳回");
                n1.setTime(asTime(a1.get("approveTime")));
                n1.setRemark(str(a1.get("remark")));
            } else if (status == 0 && curLevel == 1) {
                n1.setStatus("current");
                n1.setStatusText("待审批");
            } else {
                n1.setStatus("waiting");
                n1.setStatusText("未开始");
            }
        }
        chain.add(n1);

        // ---- 节点 2：学工主管 ----
        LeaveChainNode n2 = new LeaveChainNode();
        n2.setLevel(2);
        n2.setTitle("学工主管审批");
        n2.setApproverRole("学工主管");
        Map<String, Object> supervisor = leaveMapper.findSupervisor();
        n2.setApproverName(supervisor == null ? "（未配置学工主管）" : str(supervisor.get("name")));
        n2.setApproverNo(supervisor == null ? null : str(supervisor.get("empNo")));
        boolean firstRejected = a1 != null && num(a1.get("action")) == 2;
        if (firstRejected) {
            n2.setStatus("skipped");
            n2.setStatusText("一级已驳回，流程终止");
        } else if (!needSecond) {
            n2.setStatus("skipped");
            n2.setStatusText("3 天以内，无需二级审批");
        } else if (a2 != null) {
            boolean pass = num(a2.get("action")) == 1;
            n2.setStatus(pass ? "done" : "rejected");
            n2.setStatusText(pass ? "已通过" : "已驳回");
            n2.setTime(asTime(a2.get("approveTime")));
            n2.setRemark(str(a2.get("remark")));
        } else if (status == 0 && curLevel == 2) {
            n2.setStatus("current");
            n2.setStatusText("待审批");
        } else {
            n2.setStatus("waiting");
            n2.setStatusText("未开始");
        }
        chain.add(n2);

        return chain;
    }

    private boolean isMaster(HxtLeave leave, Integer empId) {
        if (empId == null || leave.getClazzId() == null) return false;
        Clazz clazz = clazzMapper.getById(leave.getClazzId());
        return clazz != null && empId.equals(clazz.getMasterId());
    }

    private static int num(Object v) {
        return v instanceof Number n ? n.intValue() : 0;
    }

    private static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private static java.time.LocalDateTime asTime(Object v) {
        if (v == null) return null;
        if (v instanceof java.time.LocalDateTime l) return l;
        if (v instanceof java.sql.Timestamp t) return t.toLocalDateTime();
        if (v instanceof java.util.Date d) return new java.sql.Timestamp(d.getTime()).toLocalDateTime();
        return null;
    }

    @Override
    public List<HxtLeave> pendingForCurrentTeacher() {
        Integer empId = com.huixuetong.utils.CurrentHolder.getId();
        List<HxtLeave> list = leaveMapper.findPendingForMaster(empId);
        if (isSupervisor(empId)) {
            list.addAll(leaveMapper.findPendingForSupervisor());
        }
        list.forEach(this::fillStatusText);
        return list;
    }

    @Override
    public List<HxtLeave> handledBy(Integer empId) {
        List<HxtLeave> list = leaveMapper.findHandledBy(empId);
        list.forEach(this::fillStatusText);
        return list;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approve(Integer leaveId, Integer empId, Integer action, String remark) {
        if (action == null || (action != 1 && action != 2)) {
            throw new IllegalArgumentException("审批动作只能是 1 通过 / 2 驳回");
        }
        HxtLeave leave = leaveMapper.findById(leaveId);
        if (leave == null) {
            throw new IllegalArgumentException("请假单不存在");
        }
        if (leave.getStatus() == null || leave.getStatus() != 0) {
            throw new IllegalArgumentException("该请假单已处理，不能重复审批");
        }

        int level = leave.getCurrentLevel() == null ? 1 : leave.getCurrentLevel();
        checkApprover(leave, level, empId);

        if (action == 2) {
            leaveMapper.updateStatus(leaveId, 2, 0, empId, LocalDateTime.now(), remark);
            leaveMapper.insertApproval(leaveId, level, empId, 2, remark);
            log.info("请假驳回: leaveId={}, level={}, empId={}", leaveId, level, empId);
            return;
        }

        boolean needSecondLevel = level == 1
                && leave.getTotalDays() != null
                && leave.getTotalDays().compareTo(BigDecimal.valueOf(TWO_LEVEL_DAYS)) > 0;

        if (needSecondLevel) {
            // 一级通过 → 转学工主管；此时不写 final 审批时间
            leaveMapper.updateStatus(leaveId, 0, 2, null, null, null);
            leaveMapper.insertApproval(leaveId, 1, empId, 1, remark);
            log.info("请假一级通过，转学工主管: leaveId={}, empId={}", leaveId, empId);
        } else {
            leaveMapper.updateStatus(leaveId, 1, 0, empId, LocalDateTime.now(), remark);
            leaveMapper.insertApproval(leaveId, level, empId, 1, remark);
            log.info("请假通过（终审）: leaveId={}, level={}, empId={}", leaveId, level, empId);
        }
    }

    /** 权限校验：一级必须是该班班主任，二级必须是学工主管 */
    private void checkApprover(HxtLeave leave, int level, Integer empId) {
        if (level == 1) {
            Clazz clazz = clazzMapper.getById(leave.getClazzId());
            if (clazz == null || clazz.getMasterId() == null || !clazz.getMasterId().equals(empId)) {
                throw new com.huixuetong.exception.ForbiddenException("只有该班班主任可以审批一级请假");
            }
            return;
        }
        if (!isSupervisor(empId)) {
            throw new com.huixuetong.exception.ForbiddenException("只有学工主管可以审批二级请假");
        }
    }

    private boolean isSupervisor(Integer empId) {
        Emp emp = empMapper.getById(empId);
        return emp != null && emp.getJob() != null && emp.getJob() == JOB_SUPERVISOR;
    }

    private void fillStatusText(HxtLeave leave) {
        if (leave.getStatus() == null) return;
        String text = switch (leave.getStatus()) {
            case 1 -> "已通过";
            case 2 -> "已驳回";
            default -> (leave.getCurrentLevel() != null && leave.getCurrentLevel() == 2)
                    ? "待学工主管审批" : "待班主任审批";
        };
        leave.setStatusText(text);
    }
}
