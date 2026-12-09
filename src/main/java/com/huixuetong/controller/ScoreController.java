package com.huixuetong.controller;

import com.huixuetong.security.annotation.RequiresRole;
import com.huixuetong.exception.ForbiddenException;

import com.huixuetong.ai.cache.AiAnswerCache;
import com.huixuetong.mapper.*;
import com.huixuetong.utils.PageQuery;
import com.huixuetong.pojo.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.util.StringUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@Slf4j
@RequestMapping("/scores")
@RestController
@Tag(name = "成绩管理", description = "成绩的增删改查与统计接口")
@RequiresRole(value = {"TEACHER"}, description = "成绩管理")
public class ScoreController {

    @Autowired private ScoreMapper scoreMapper;
    @Autowired private ExamMapper examMapper;
    @Autowired private AiAnswerCache aiAnswerCache;
    @Autowired private com.huixuetong.security.scope.ScopeHelper scopeHelper;
    @Autowired private StudentMapper studentMapper;
    @Autowired private ClazzMapper clazzMapper;

    /** 分页（按考试筛选，无 examId 时查全部） */
    @Operation(summary = "成绩分页查询")
    @GetMapping
    public Result page(@RequestParam(defaultValue = "1") int page,
                       @RequestParam(defaultValue = "10") int pageSize,
                       @RequestParam(required = false) Integer examId,
                       @RequestParam(required = false) String studentName) {
        PageQuery q = PageQuery.of(page, pageSize);
        boolean admin = scopeHelper.isAdmin();
        Integer uid = com.huixuetong.utils.CurrentHolder.getId();
        List<Integer> masterIds = admin ? null : scopeHelper.masterClazzIds();
        if (examId != null) {
            Exam exam = examMapper.getById(examId);
            if (exam == null) {
                return Result.error(404, "考试不存在");
            }
            if (!scopeHelper.canSeeScore(exam.getClazzId(), exam.getCourseId())) {
                return Result.error(403, "无权查看该课程的成绩");
            }
        }
        List<Score> rows = scoreMapper.findPage(examId, studentName, !admin, uid, masterIds,
                q.offset(), q.limit());
        long total = scoreMapper.countPage(examId, studentName, !admin, uid, masterIds);
        return Result.success(new PageResult<>(total, rows));
    }

    @Operation(summary = "我可见的班级", description = "成绩台账班级下拉：教师只看负责范围，ADMIN 全量")
    @GetMapping("/my-clazzs")
    public Result myClazzs() {
        List<Integer> ids = scopeHelper.visibleClazzIds();
        if (ids == null) return Result.success(clazzMapper.listAll());
        if (ids.isEmpty()) return Result.success(List.of());
        return Result.success(clazzMapper.findByIds(ids));
    }

    @Operation(summary = "成绩台账", description = "按班级导出「学生 × 考试」成绩矩阵")
    @GetMapping("/ledger")
    public Result ledger(@RequestParam Integer clazzId) {
        List<Exam> exams = examMapper.findByClazzId(clazzId).stream()
                .filter(e -> scopeHelper.canSeeScore(clazzId, e.getCourseId()))
                .toList();
        if (exams.isEmpty()) {
            return Result.error(403, "无权查看该班级成绩：你不是这个班的班主任，也没有在这里任教");
        }

        StudentQueryParam sp = new StudentQueryParam();
        sp.setClazzId(clazzId);
        sp.setPage(1);
        sp.setPageSize(500);
        List<Student> students = studentMapper.pageList(sp);

        Map<Integer, Map<Integer, java.math.BigDecimal>> bucket = new HashMap<>();
        for (Exam exam : exams) {
            for (Score sc : scoreMapper.findByExamId(exam.getId())) {
                bucket.computeIfAbsent(sc.getStudentId(), k -> new HashMap<>())
                      .put(exam.getId(), sc.getScore());
            }
        }

        List<Map<String, Object>> rows = new ArrayList<>();
        for (Student st : students) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("studentId", st.getId());
            row.put("no", st.getNo());
            row.put("name", st.getName());
            Map<Integer, java.math.BigDecimal> scores =
                    bucket.getOrDefault(st.getId(), Map.of());
            row.put("scores", scores);
            rows.add(row);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("exams", exams);
        result.put("rows", rows);
        return Result.success(result);
    }

    @Operation(summary = "查询学员成绩")
    @GetMapping("/student/{studentId}")
    public Result getByStudent(@PathVariable Integer studentId) {
        Student stu = studentMapper.getById(studentId);
        if (stu == null) {
            return Result.error(404, "学员不存在");
        }
        if (scopeHelper.isAdmin() || scopeHelper.masterOf(stu.getClazzId())) {
            return Result.success(scoreMapper.findByStudentId(studentId));
        }
        List<Integer> myCourses = scopeHelper.myCourseIdsIn(stu.getClazzId());
        if (myCourses.isEmpty()) {
            return Result.error(403, "无权查看该学员成绩");
        }
        Map<Integer, Integer> courseOfExam = new HashMap<>();
        for (Exam e : examMapper.findByClazzId(stu.getClazzId())) {
            courseOfExam.put(e.getId(), e.getCourseId());
        }
        List<Score> visible = scoreMapper.findByStudentId(studentId).stream()
                .filter(sc -> {
                    Integer courseId = courseOfExam.get(sc.getExamId());
                    return courseId != null && myCourses.contains(courseId);
                })
                .toList();
        return Result.success(visible);
    }

    @Operation(summary = "考试成绩统计")
    @GetMapping("/exam/{examId}/stats")
    public Result stats(@PathVariable Integer examId) {
        Exam exam = examMapper.getById(examId);
        if (exam == null) {
            return Result.error(404, "考试不存在");
        }
        if (!scopeHelper.canSeeScore(exam.getClazzId(), exam.getCourseId())) {
            return Result.error(403, "无权查看该课程的成绩统计");
        }
        Map<String, Object> s = scoreMapper.getExamStats(examId);
        if (s == null) return Result.error(404, "无数据");
        Object avg = s.get("avg_score");
        return Result.success(Map.of("totalCount", s.getOrDefault("total_count", 0),
                "avgScore", avg != null ? String.format("%.1f", ((Number) avg).doubleValue()) : "0",
                "maxScore", s.getOrDefault("max_score", 0), "minScore", s.getOrDefault("min_score", 0),
                "failCount", s.getOrDefault("fail_count", 0)));
    }

    @Operation(summary = "考试成绩排名")
    @GetMapping("/exam/{examId}/ranking")
    public Result ranking(@PathVariable Integer examId) {
        Exam exam = examMapper.getById(examId);
        if (exam == null) {
            return Result.error(404, "考试不存在");
        }
        if (!scopeHelper.canSeeScore(exam.getClazzId(), exam.getCourseId())) {
            return Result.error(403, "无权查看该课程的排名");
        }
        return Result.success(scoreMapper.findByExamId(examId));
    }

    /** 成绩写权限：只有任课教师（或 ADMIN）能录改，班主任只读 */
    private void assertCanEditExam(Integer examId) {
        if (examId == null) {
            throw new ForbiddenException("考试信息不能为空");
        }
        Exam exam = examMapper.getById(examId);
        if (exam == null) {
            throw new ForbiddenException("考试不存在");
        }
        if (!scopeHelper.canEditScore(exam.getClazzId(), exam.getCourseId())) {
            throw new ForbiddenException("只有该课程的任课教师可以录改成绩，班主任仅可查看");
        }
    }

    /** 新增成绩 */
    @Operation(summary = "新增成绩")
    @PostMapping
    public Result add(@RequestBody Score score) {
        if (score.getExamId() == null || score.getStudentId() == null) return Result.error(400, "考试ID和学员ID不能为空");
        assertCanEditExam(score.getExamId());
        scoreMapper.insert(score);
        aiAnswerCache.clear();
        return Result.success();
    }

    @Operation(summary = "修改成绩")
    @PutMapping
    public Result update(@RequestBody Score score) {
        if (score.getId() == null) return Result.error(400, "ID不能为空");
        Integer studentId = score.getStudentId();
        if (studentId == null) {
            Score old = scoreMapper.findById(score.getId());
            studentId = old == null ? null : old.getStudentId();
        }
        Score current = scoreMapper.findById(score.getId());
        assertCanEditExam(current == null ? null : current.getExamId());
        if (current != null && !scopeHelper.canSeeStudent(current.getStudentId())) {
            throw new ForbiddenException("只能修改本班学员的成绩");
        }
        scoreMapper.update(score);
        aiAnswerCache.clear();
        return Result.success();
    }

    @Operation(summary = "删除成绩")
    @DeleteMapping("/{id}")
    public Result delete(@PathVariable Integer id) {
        Score old = scoreMapper.findById(id);
        if (old != null) {
            assertCanEditExam(old.getExamId());
            if (!scopeHelper.canSeeStudent(old.getStudentId())) {
                throw new ForbiddenException("只能删除本班学员的成绩");
            }
        }
        scoreMapper.deleteById(id);
        aiAnswerCache.clear();
        return Result.success();
    }

    @Operation(summary = "批量删除成绩")
    @DeleteMapping("/batch/{ids}")
    public Result deleteBatch(@PathVariable String ids) {
        List<Integer> idList = Arrays.stream(ids.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Integer::parseInt)
                .toList();
        for (Integer id : idList) {
            Score old = scoreMapper.findById(id);
            if (old != null) {
                assertCanEditExam(old.getExamId());
                if (!scopeHelper.canSeeStudent(old.getStudentId())) {
                    throw new ForbiddenException("包含无权操作的成绩记录");
                }
            }
        }
        if (!idList.isEmpty()) scoreMapper.deleteByIds(idList);
        aiAnswerCache.clear();
        return Result.success();
    }
}