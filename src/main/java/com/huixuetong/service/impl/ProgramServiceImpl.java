package com.huixuetong.service.impl;

import com.huixuetong.mapper.ClazzMapper;
import com.huixuetong.mapper.ProgramCourseMapper;
import com.huixuetong.mapper.ProgramMapper;
import com.huixuetong.mapper.ScoreMapper;
import com.huixuetong.mapper.StudentMapper;
import com.huixuetong.pojo.Clazz;
import com.huixuetong.pojo.HxtProgram;
import com.huixuetong.pojo.HxtProgramCourse;
import com.huixuetong.pojo.PageResult;
import com.huixuetong.pojo.Score;
import com.huixuetong.pojo.Student;
import com.huixuetong.service.ProgramService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProgramServiceImpl implements ProgramService {

    private final ProgramMapper programMapper;
    private final ProgramCourseMapper programCourseMapper;
    private final ClazzMapper clazzMapper;
    private final StudentMapper studentMapper;
    private final ScoreMapper scoreMapper;

    @Override
    public PageResult<HxtProgram> page(String name, String major, Integer grade, int page, int pageSize) {
        long total = programMapper.count(name, major, grade);
        List<HxtProgram> rows = programMapper.pageList(name, major, grade, (page - 1) * pageSize, pageSize);
        return new PageResult<>(total, rows);
    }

    @Override
    public List<HxtProgram> listAll() {
        return programMapper.findAllEnabled();
    }

    @Override
    public HxtProgram getById(Integer id) {
        return programMapper.getById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void add(HxtProgram program) {
        if (program.getMajor() == null || program.getMajor().isBlank()) {
            throw new IllegalArgumentException("专业不能为空");
        }
        if (program.getGrade() == null) {
            throw new IllegalArgumentException("年级不能为空");
        }
        if (program.getTermCount() == null || program.getTermCount() <= 0) {
            program.setTermCount(8);
        }
        if (program.getTotalCredit() == null) {
            program.setTotalCredit(BigDecimal.ZERO);
        }
        programMapper.insert(program);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(HxtProgram program) {
        if (program.getId() == null) {
            throw new IllegalArgumentException("方案 ID 不能为空");
        }
        HxtProgram old = programMapper.getById(program.getId());
        if (old == null) {
            throw new IllegalArgumentException("方案不存在");
        }
        if (old.getClazzCount() != null && old.getClazzCount() > 0
                && program.getTotalCredit() != null
                && old.getTotalCredit() != null
                && program.getTotalCredit().compareTo(old.getTotalCredit()) != 0) {
            log.warn("方案 {} 已被 {} 个班级绑定，总学分由 {} 改为 {}",
                    old.getId(), old.getClazzCount(), old.getTotalCredit(), program.getTotalCredit());
        }
        programMapper.update(program);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Integer id) {
        int bound = programMapper.countBoundClazz(id);
        if (bound > 0) {
            throw new IllegalArgumentException("该方案已被 " + bound + " 个班级绑定，请先解绑再删除");
        }
        programCourseMapper.deleteByProgram(id);
        programMapper.deleteById(id);
    }

    @Override
    public List<HxtProgramCourse> courses(Integer programId) {
        return programCourseMapper.findByProgram(programId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addCourse(Integer programId, HxtProgramCourse item) {
        if (item.getCourseId() == null) {
            throw new IllegalArgumentException("请选择课程");
        }
        if (item.getTermNo() == null || item.getTermNo() < 1) {
            throw new IllegalArgumentException("请填写修读学期（从 1 开始）");
        }
        HxtProgram program = programMapper.getById(programId);
        if (program == null) {
            throw new IllegalArgumentException("方案不存在");
        }
        if (item.getTermNo() > program.getTermCount()) {
            throw new IllegalArgumentException("修读学期不能超过学制学期数 " + program.getTermCount());
        }
        item.setProgramId(programId);
        if (item.getCourseType() == null) {
            item.setCourseType(1);
        }
        if (item.getCredit() == null) {
            item.setCredit(BigDecimal.ZERO);
        }
        if (item.getHours() == null) {
            item.setHours(0);
        }
        programCourseMapper.insert(item);
        syncTotalCredit(programId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateCourse(HxtProgramCourse item) {
        if (item.getId() == null) {
            throw new IllegalArgumentException("方案课程 ID 不能为空");
        }
        HxtProgramCourse old = programCourseMapper.getById(item.getId());
        if (old == null) {
            throw new IllegalArgumentException("方案课程不存在");
        }
        item.setProgramId(old.getProgramId());
        programCourseMapper.update(item);
        syncTotalCredit(old.getProgramId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCourse(Integer pcId) {
        HxtProgramCourse old = programCourseMapper.getById(pcId);
        if (old == null) {
            throw new IllegalArgumentException("方案课程不存在");
        }
        programCourseMapper.deleteById(pcId);
        syncTotalCredit(old.getProgramId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void bindClazz(Integer clazzId, Integer programId, Integer currentTermNo) {
        Clazz clazz = clazzMapper.getById(clazzId);
        if (clazz == null) {
            throw new IllegalArgumentException("班级不存在");
        }
        if (programId != null && programMapper.getById(programId) == null) {
            throw new IllegalArgumentException("方案不存在");
        }
        int term = currentTermNo == null ? 1 : currentTermNo;
        if (term < 1) {
            throw new IllegalArgumentException("当前学期必须从 1 开始");
        }
        clazzMapper.bindProgram(clazzId, programId, term);
    }

    @Override
    public Map<String, Object> studentProgram(Integer studentId) {
        Map<String, Object> result = new LinkedHashMap<>();
        Student student = studentMapper.getById(studentId);
        if (student == null || student.getClazzId() == null) {
            result.put("message", "尚未分配班级，暂无培养方案");
            result.put("terms", List.of());
            return result;
        }
        Clazz clazz = clazzMapper.getById(student.getClazzId());
        if (clazz == null || clazz.getProgramId() == null) {
            result.put("clazzName", clazz == null ? null : clazz.getName());
            result.put("message", "本班尚未绑定培养方案");
            result.put("terms", List.of());
            return result;
        }
        HxtProgram program = programMapper.getById(clazz.getProgramId());
        List<HxtProgramCourse> courses = programCourseMapper.findByProgram(clazz.getProgramId());

        Map<Integer, Map<String, Object>> scoreByCourse = new HashMap<>();
        for (Map<String, Object> row : scoreMapper.findCourseScores(studentId)) {
            Integer courseId = toInt(row.get("courseId"));
            if (courseId != null) {
                scoreByCourse.put(courseId, row);
            }
        }

        int currentTerm = clazz.getCurrentTermNo() == null ? 1 : clazz.getCurrentTermNo();
        BigDecimal earned = BigDecimal.ZERO;
        BigDecimal total = BigDecimal.ZERO;

        // 按学期分组，保持 term_no 升序
        Map<Integer, List<Map<String, Object>>> termMap = new LinkedHashMap<>();
        for (HxtProgramCourse pc : courses) {
            int termNo = pc.getTermNo() == null ? 1 : pc.getTermNo();
            BigDecimal credit = pc.getCredit() == null ? BigDecimal.ZERO : pc.getCredit();
            total = total.add(credit);

            Map<String, Object> row = scoreByCourse.get(pc.getCourseId());
            String state;
            BigDecimal score = null;
            if (row != null && toInt(row.get("passed")) != null && toInt(row.get("passed")) == 1) {
                state = "已修";
                score = toDecimal(row.get("score"));
                earned = earned.add(credit);
            } else if (row != null) {
                state = "未通过";
                score = toDecimal(row.get("score"));
            } else if (termNo == currentTerm) {
                state = "在读";
            } else {
                state = "未修";
            }

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("programCourseId", pc.getId());
            item.put("courseId", pc.getCourseId());
            item.put("courseName", pc.getCourseName());
            item.put("courseType", pc.getCourseType());
            item.put("credit", credit);
            item.put("hours", pc.getHours());
            item.put("hours", pc.getHours());
            item.put("teacherName", pc.getTeacherName());
            item.put("state", state);
            item.put("score", score);
            termMap.computeIfAbsent(termNo, k -> new ArrayList<>()).add(item);
        }

        List<Map<String, Object>> terms = new ArrayList<>();
        for (Map.Entry<Integer, List<Map<String, Object>>> e : termMap.entrySet()) {
            Map<String, Object> term = new LinkedHashMap<>();
            term.put("termNo", e.getKey());
            term.put("courses", e.getValue());
            terms.add(term);
        }

        result.put("programId", program == null ? null : program.getId());
        result.put("programName", program == null ? null : program.getName());
        result.put("major", program == null ? null : program.getMajor());
        result.put("clazzName", clazz.getName());
        result.put("currentTermNo", currentTerm);
        result.put("termCount", program == null ? null : program.getTermCount());
        result.put("totalCredit", total);
        result.put("earnedCredit", earned);
        result.put("terms", terms);
        return result;
    }

    private void syncTotalCredit(Integer programId) {
        BigDecimal sum = programCourseMapper.sumCredit(programId);
        HxtProgram p = programMapper.getById(programId);
        if (p == null) {
            return;
        }
        p.setTotalCredit(sum == null ? BigDecimal.ZERO : sum);
        p.setStatus(p.getStatus() == null ? 1 : p.getStatus());
        p.setName(p.getName());
        programMapper.update(p);
    }

    private static Integer toInt(Object v) {
        return v instanceof Number n ? n.intValue() : null;
    }

    private static BigDecimal toDecimal(Object v) {
        if (v instanceof BigDecimal b) {
            return b;
        }
        return v instanceof Number n ? BigDecimal.valueOf(n.doubleValue()) : null;
    }
}
