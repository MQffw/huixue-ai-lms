package com.huixuetong.service;

import com.huixuetong.mapper.ClazzMapper;
import com.huixuetong.mapper.ProgramCourseMapper;
import com.huixuetong.mapper.ProgramMapper;
import com.huixuetong.mapper.ScoreMapper;
import com.huixuetong.mapper.StudentMapper;
import com.huixuetong.pojo.Clazz;
import com.huixuetong.pojo.HxtProgram;
import com.huixuetong.pojo.HxtProgramCourse;
import com.huixuetong.pojo.Student;
import com.huixuetong.service.impl.ProgramServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

/**
 * 培养方案：学生端「我的培养方案」的状态判定。
 * 已修 = 有及格成绩；在读 = 当前学期且无成绩；未修 = 其它。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("培养方案服务")
class ProgramServiceTest {

    @InjectMocks
    private ProgramServiceImpl programService;

    @Mock
    private ProgramMapper programMapper;
    @Mock
    private ProgramCourseMapper programCourseMapper;
    @Mock
    private ClazzMapper clazzMapper;
    @Mock
    private StudentMapper studentMapper;
    @Mock
    private ScoreMapper scoreMapper;

    private Student student(int id, int clazzId) {
        Student s = new Student();
        s.setId(id);
        s.setClazzId(clazzId);
        return s;
    }

    private Clazz clazz(int id, Integer programId, int currentTermNo) {
        Clazz c = new Clazz();
        c.setId(id);
        c.setName("计算机2301");
        c.setProgramId(programId);
        c.setCurrentTermNo(currentTermNo);
        return c;
    }

    private HxtProgramCourse course(int courseId, String name, int termNo, double credit) {
        HxtProgramCourse pc = new HxtProgramCourse();
        pc.setId(courseId * 10);
        pc.setProgramId(1);
        pc.setCourseId(courseId);
        pc.setCourseName(name);
        pc.setTermNo(termNo);
        pc.setCourseType(1);
        pc.setCredit(BigDecimal.valueOf(credit));
        pc.setHours(48);
        return pc;
    }

    @Test
    @DisplayName("班级未绑定方案：返回提示而不是空指针")
    void studentProgramWithoutProgram() {
        when(studentMapper.getById(1)).thenReturn(student(1, 10));
        when(clazzMapper.getById(10)).thenReturn(clazz(10, null, 1));

        Map<String, Object> result = programService.studentProgram(1);

        assertTrue(String.valueOf(result.get("message")).contains("尚未绑定"));
        assertEquals(List.of(), result.get("terms"));
    }

    @Test
    @DisplayName("状态判定：已修 / 在读 / 未修 三类各归其位，学分只累加已修")
    void studentProgramStates() {
        when(studentMapper.getById(1)).thenReturn(student(1, 10));
        when(clazzMapper.getById(10)).thenReturn(clazz(10, 1, 2));
        HxtProgram program = new HxtProgram();
        program.setId(1);
        program.setName("计算机2023级培养方案");
        program.setMajor("计算机");
        program.setTermCount(8);
        when(programMapper.getById(1)).thenReturn(program);

        when(programCourseMapper.findByProgram(1)).thenReturn(List.of(
                course(11, "高等数学", 1, 4.0),   // 有及格成绩 -> 已修
                course(12, "数据结构", 2, 3.0),   // 第 2 学期无成绩 -> 在读
                course(13, "操作系统", 3, 3.0)    // 第 3 学期无成绩 -> 未修
        ));
        when(scoreMapper.findCourseScores(anyInt())).thenReturn(List.of(
                Map.of("courseId", 11, "score", 87.5, "passed", 1),
                Map.of("courseId", 12, "score", 52.0, "passed", 0)
        ));

        Map<String, Object> result = programService.studentProgram(1);

        assertEquals("计算机2023级培养方案", result.get("programName"));
        assertEquals(2, result.get("currentTermNo"));
        assertEquals(BigDecimal.valueOf(4.0).doubleValue(),
                ((BigDecimal) result.get("earnedCredit")).doubleValue(), 0.001);
        assertEquals(BigDecimal.valueOf(10.0).doubleValue(),
                ((BigDecimal) result.get("totalCredit")).doubleValue(), 0.001);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> terms = (List<Map<String, Object>>) result.get("terms");
        assertEquals(3, terms.size());
        assertEquals("已修", firstCourseState(terms, 1));
        assertEquals("未通过", firstCourseState(terms, 2));
        assertEquals("未修", firstCourseState(terms, 3));
    }

    @SuppressWarnings("unchecked")
    private String firstCourseState(List<Map<String, Object>> terms, int termNo) {
        return terms.stream()
                .filter(t -> ((Integer) t.get("termNo")) == termNo)
                .map(t -> (List<Map<String, Object>>) t.get("courses"))
                .flatMap(List::stream)
                .map(c -> String.valueOf(c.get("state")))
                .findFirst()
                .orElse(null);
    }
}
