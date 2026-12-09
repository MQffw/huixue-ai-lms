package com.huixuetong.ai;

import com.huixuetong.ai.tool.SqlQueryTools;
import com.huixuetong.security.scope.ScopeHelper;
import com.huixuetong.security.sql.SecureSqlExecutor;
import com.huixuetong.utils.CurrentHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * SQL 兜底工具的数据权限测试（E3 加固）
 *
 * 学生：全禁；教师：禁触 student/score/attendance/exam；管理员：不限。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("SqlQueryTools 数据权限")
class SqlQueryToolsTest {

    @InjectMocks private SqlQueryTools sqlQueryTools;
    @Mock private SecureSqlExecutor secureSqlExecutor;
    @Mock private ScopeHelper scopeHelper;

    @AfterEach
    void clean() {
        CurrentHolder.remove();
    }

    private void loginAs(String role) {
        CurrentHolder.setId(1);
        CurrentHolder.setRole(role);
    }

    @Test
    @DisplayName("学生完全禁止自定义查询")
    void studentDenied() {
        when(scopeHelper.isStudent()).thenReturn(true);
        String result = sqlQueryTools.executeReadOnlyQuery("SELECT * FROM clazz LIMIT 100");
        assertTrue(result.startsWith("[安全限制]"));
        verifyNoInteractions(secureSqlExecutor);
    }

    @Test
    @DisplayName("教师查学生明细表被拒绝（含 JOIN）")
    void teacherDeniedOnSensitiveJoin() {
        when(scopeHelper.isStudent()).thenReturn(false);
        when(scopeHelper.isTeacher()).thenReturn(true);
        String sql = "SELECT s.name, sc.score FROM score sc JOIN student s ON s.id = sc.student_id LIMIT 100";
        String result = sqlQueryTools.executeReadOnlyQuery(sql);
        assertTrue(result.startsWith("[安全限制]"));
        assertTrue(result.contains("student/score/attendance/exam"));
        verifyNoInteractions(secureSqlExecutor);
    }

    @Test
    @DisplayName("教师查学生表子查询也被拒绝")
    void teacherDeniedOnSubquery() {
        when(scopeHelper.isStudent()).thenReturn(false);
        when(scopeHelper.isTeacher()).thenReturn(true);
        String sql = "SELECT name FROM clazz WHERE id IN (SELECT clazz_id FROM attendance WHERE status = 5) LIMIT 100";
        String result = sqlQueryTools.executeReadOnlyQuery(sql);
        assertTrue(result.startsWith("[安全限制]"));
        verifyNoInteractions(secureSqlExecutor);
    }

    @Test
    @DisplayName("教师查公共表（课程/班级）正常放行")
    void teacherAllowedOnPublicTables() {
        when(scopeHelper.isStudent()).thenReturn(false);
        when(scopeHelper.isTeacher()).thenReturn(true);
        when(secureSqlExecutor.executeQuery(anyString())).thenReturn("[]");
        String result = sqlQueryTools.executeReadOnlyQuery("SELECT id, name FROM course LIMIT 100");
        assertEquals("[]", result);
        verify(secureSqlExecutor).executeQuery("SELECT id, name FROM course LIMIT 100");
    }

    @Test
    @DisplayName("管理员不受敏感表限制")
    void adminAllowedOnSensitiveTables() {
        when(scopeHelper.isStudent()).thenReturn(false);
        when(scopeHelper.isTeacher()).thenReturn(false);
        when(secureSqlExecutor.executeQuery(anyString())).thenReturn("[]");
        String result = sqlQueryTools.executeReadOnlyQuery("SELECT COUNT(*) AS cnt FROM student LIMIT 100");
        assertEquals("[]", result);
        verify(secureSqlExecutor).executeQuery(anyString());
    }
}
