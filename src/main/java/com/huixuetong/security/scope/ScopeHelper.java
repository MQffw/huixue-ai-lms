package com.huixuetong.security.scope;

import com.huixuetong.mapper.ClazzMapper;
import com.huixuetong.mapper.CourseScheduleMapper;
import com.huixuetong.mapper.ExamMapper;
import com.huixuetong.mapper.StudentMapper;
import com.huixuetong.pojo.Exam;
import com.huixuetong.pojo.Student;
import com.huixuetong.utils.CurrentHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 数据范围助手（P0-1）
 * <p>
 * ADMIN   —— 不限（返回 null）
 * TEACHER —— 自己当班主任的班 ∪ 自己任课的班
 * STUDENT —— 自己所在班
 * <p>
 * 用法：Mapper 接收 {@code List<Integer> clazzIds}，为 null 时不加条件。
 */
@Component
@RequiredArgsConstructor
public class ScopeHelper {

    private final ClazzMapper clazzMapper;
    private final CourseScheduleMapper scheduleMapper;
    private final StudentMapper studentMapper;
    private final ExamMapper examMapper;

    public boolean isAdmin() {
        return "ADMIN".equalsIgnoreCase(CurrentHolder.getRole());
    }

    public boolean isTeacher() {
        return "TEACHER".equalsIgnoreCase(CurrentHolder.getRole());
    }

    public boolean isStudent() {
        return CurrentHolder.isStudent();
    }

    /**
     * 当前登录人可见的班级 ID；ADMIN 返回 null 表示不限制
     */
    public List<Integer> visibleClazzIds() {
        if (isAdmin()) {
            return null;
        }
        Integer uid = CurrentHolder.getId();
        if (uid == null) {
            return List.of();
        }
        if (isStudent()) {
            Student self = studentMapper.getById(uid);
            return self != null && self.getClazzId() != null ? List.of(self.getClazzId()) : List.of();
        }
        LinkedHashSet<Integer> ids = new LinkedHashSet<>();
        ids.addAll(clazzMapper.findIdsByMasterId(uid));
        ids.addAll(scheduleMapper.findClazzIdsByTeacher(uid));
        return new ArrayList<>(ids);
    }

    // ==================== 两条授权边：带班（班级级）/ 任课（班级×课程） ====================

    /** 带班边：我是不是这个班的班主任（辅导员）。ADMIN 恒 true */
    public boolean masterOf(Integer clazzId) {
        if (clazzId == null) {
            return false;
        }
        if (isAdmin()) {
            return true;
        }
        Integer uid = CurrentHolder.getId();
        return uid != null && clazzMapper.countMaster(clazzId, uid) > 0;
    }

    /** 任课边：我是否在这个班教这门课。ADMIN 恒 true */
    public boolean teacherOf(Integer clazzId, Integer courseId) {
        if (clazzId == null || courseId == null) {
            return false;
        }
        if (isAdmin()) {
            return true;
        }
        Integer uid = CurrentHolder.getId();
        return uid != null && scheduleMapper.countTeacherOf(uid, clazzId, courseId) > 0;
    }

    /**
     * 成绩可见性：班主任看本班全科，任课教师只看（我教的班 × 我教的课），取并集。
     */
    public boolean canSeeScore(Integer clazzId, Integer courseId) {
        if (isAdmin()) {
            return true;
        }
        if (masterOf(clazzId)) {
            return true;
        }
        return teacherOf(clazzId, courseId);
    }

    /** 只有任课教师能录改成绩；班主任只读 */
    public boolean canEditScore(Integer clazzId, Integer courseId) {
        return isAdmin() || teacherOf(clazzId, courseId);
    }

    /** 我带班的班级（SQL 过滤用）；ADMIN 返回 null */
    public List<Integer> masterClazzIds() {
        if (isAdmin()) {
            return null;
        }
        Integer uid = CurrentHolder.getId();
        return uid == null ? List.of() : clazzMapper.findIdsByMasterId(uid);
    }

    /** 我在某个班任教的门课程 */
    public List<Integer> myCourseIdsIn(Integer clazzId) {
        Integer uid = CurrentHolder.getId();
        return uid == null ? List.of() : scheduleMapper.findCourseIdsByTeacherAndClazz(uid, clazzId);
    }

    /** 学生本人 ID（非学生或未登录返回 null） */
    public Integer currentStudentId() {
        return isStudent() ? CurrentHolder.getId() : null;
    }

    /** 学员是否在可见范围内 */
    public boolean canSeeStudent(Integer studentId) {
        if (studentId == null) return false;
        if (isAdmin()) return true;
        if (isStudent()) return studentId.equals(CurrentHolder.getId());
        Student s = studentMapper.getById(studentId);
        if (s == null) return false;
        List<Integer> ids = visibleClazzIds();
        return ids == null || ids.contains(s.getClazzId());
    }

    /** 班级是否在可见范围内 */
    public boolean canSeeClazz(Integer clazzId) {
        if (clazzId == null) {
            return true;
        }
        List<Integer> ids = visibleClazzIds();
        return ids == null || ids.contains(clazzId);
    }

    /** 考试是否在可见范围内（按考试的班级判断） */
    public boolean canSeeExam(Integer examId) {
        if (examId == null) return false;
        if (isAdmin()) return true;
        Exam exam = examMapper.getById(examId);
        if (exam == null) return false;
        return canSeeClazz(exam.getClazzId());
    }
}
