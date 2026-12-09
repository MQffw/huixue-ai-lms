package com.huixuetong.ai.tool;

import com.huixuetong.utils.CurrentHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 「我的课表」工具：学生看本班、教师看本人授课，且不能出现"定位不到班级"这类空结果。
 */
@SpringBootTest
@DisplayName("AI 我的课表工具")
class TimetableToolTest {

    @Autowired
    private AffairsTools affairsTools;

    @AfterEach
    void clear() {
        CurrentHolder.remove();
    }

    @Test
    @DisplayName("学生账号：返回本班整学期课表")
    void studentTimetable() {
        CurrentHolder.setId(1);
        CurrentHolder.setRole("STUDENT");
        CurrentHolder.setUserType("student");

        String out = affairsTools.getMyTimetable(null, null);
        System.out.println("=== 学生课表 ===\n" + out);

        assertNotNull(out);
        assertTrue(!out.contains("无法生成个人课表"), "学生有班级时应能查到课表，实际：" + out);
    }

    @Test
    @DisplayName("教师账号：返回本人授课课表")
    void teacherTimetable() {
        CurrentHolder.setId(2);
        CurrentHolder.setRole("TEACHER");
        CurrentHolder.setUserType("teacher");

        String out = affairsTools.getMyTimetable(null, null);
        System.out.println("=== 教师课表 ===\n" + out);

        assertTrue(out.contains("宋江"), "应带上教师姓名，实际：" + out);
        assertTrue(out.contains("上课时段"), "应给出时段数，实际：" + out);
    }

    @Test
    @DisplayName("教师账号：查某一天，没有课也要明确说没有课")
    void teacherTimetableByDate() {
        CurrentHolder.setId(2);
        CurrentHolder.setRole("TEACHER");
        CurrentHolder.setUserType("teacher");

        String out = affairsTools.getMyTimetable(null, "2026-12-02");
        System.out.println("=== 教师 2026-12-02 ===\n" + out);
        assertTrue(out.contains("2026-12-02"), "应回显日期，实际：" + out);
    }

    @Test
    @DisplayName("管理员账号：明确告知没有个人课表，而不是瞎编")
    void adminHasNoPersonalTimetable() {
        CurrentHolder.setId(1);
        CurrentHolder.setRole("ADMIN");
        CurrentHolder.setUserType("teacher");

        String out = affairsTools.getMyTimetable(null, null);
        assertTrue(out.contains("管理员账号没有个人课表"), "实际：" + out);
    }
}
