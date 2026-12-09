package com.huixuetong.ai.tool;

import com.huixuetong.security.sql.SecureSqlExecutor;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 只读 SQL 查询兜底工具
 *
 * 当固定业务工具无法覆盖用户问题时，模型可生成只读 SQL，
 * 经四层沙箱（表白名单 / 只读 / 危险关键字 / 子查询深度）校验后执行。
 * 校验失败返回 [安全限制] 提示，不会执行任何写操作。
 *
 * <p>数据权限：学生账号完全禁止；教师账号禁止触碰学生明细表
 * （student / score / attendance / exam），行级数据一律走带
 * {@link com.huixuetong.security.scope.ScopeHelper} 校验的业务工具；
 * 管理员不限。</p>
 */
@Component
@RequiredArgsConstructor
public class SqlQueryTools {

    /** 学生明细表：自由 SQL 对教师也关闭，防止绕过班级数据范围 */
    private static final Set<String> SENSITIVE_TABLES = Set.of("student", "score", "attendance", "exam");

    /** 提取 SQL 中出现的所有表名（FROM / JOIN，含子查询） */
    private static final Pattern TABLE_PATTERN =
            Pattern.compile("(?:FROM|JOIN)\\s+`?([a-zA-Z_][a-zA-Z0-9_]*)`?", Pattern.CASE_INSENSITIVE);

    private final SecureSqlExecutor secureSqlExecutor;
    private final com.huixuetong.security.scope.ScopeHelper scopeHelper;

    @Tool(description = """
            只读SQL查询兜底工具：当其他业务工具无法回答用户问题时使用。
            规则：
              - 只能执行 SELECT 查询，禁止任何写操作
              - 只能访问白名单表：emp, clazz, course, course_schedule, notice, hxt_knowledge_doc, hxt_tool_call_log, hxt_token_usage
              - 教师账号不能查询 student/score/attendance/exam（学生明细请用业务工具）
              - 最多返回 100 条记录，SQL 末尾请加 LIMIT 100
            返回：JSON 数组字符串；被拦截时返回 [安全限制] 说明
            示例：查课程列表 → SELECT id, name, subject FROM course LIMIT 100
            """)
    public String executeReadOnlyQuery(String sql) {
        if (scopeHelper.isStudent()) {
            return "[安全限制] 学生账号不支持自定义查询，请使用业务功能查询本人数据";
        }
        if (scopeHelper.isTeacher() && touchesSensitiveTables(sql)) {
            return "[安全限制] 自定义查询不能访问 student/score/attendance/exam 等学生数据表，"
                    + "请使用学员、考勤、成绩相关的业务工具查询";
        }
        return secureSqlExecutor.executeQuery(sql);
    }

    private boolean touchesSensitiveTables(String sql) {
        if (sql == null || sql.isBlank()) {
            return false;
        }
        Set<String> tables = new LinkedHashSet<>();
        Matcher matcher = TABLE_PATTERN.matcher(sql);
        while (matcher.find()) {
            tables.add(matcher.group(1).toLowerCase());
        }
        for (String table : tables) {
            if (SENSITIVE_TABLES.contains(table)) {
                return true;
            }
        }
        return false;
    }
}