package com.huixuetong.utils;

import java.time.Year;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 账号编号规范：4 位年份 + 1 位身份码 + 5 位顺序号（共 10 位）
 * <p>
 * 身份码：1 学生 / 2 教师 / 3 管理员。
 * 例：2026100001（学生）、2026200002（教师）、2026300001（管理员）。
 */
public final class AccountNoUtils {

    public static final int TYPE_STUDENT = 1;
    public static final int TYPE_TEACHER = 2;
    public static final int TYPE_ADMIN = 3;

    private static final Pattern PATTERN = Pattern.compile("^\\d{4}([123])\\d{5}$");

    private AccountNoUtils() {
    }

    /** 生成下一个账号：年份 + 身份码 + 5 位序号 */
    public static String build(int type, int seq) {
        return Year.now().getValue() + String.valueOf(type) + String.format("%05d", seq);
    }

    /** 当前年份 + 身份码，用于查询已有最大序号 */
    public static String prefixOf(int type) {
        return Year.now().getValue() + String.valueOf(type);
    }

    /** 解析身份码；格式不合法返回 null */
    public static Integer typeOf(String no) {
        if (no == null) return null;
        Matcher m = PATTERN.matcher(no.trim());
        return m.matches() ? Integer.valueOf(m.group(1)) : null;
    }

    public static boolean isValid(String no) {
        return typeOf(no) != null;
    }

    /**
     * 校验账号格式与身份码
     *
     * @param expectType 期望身份码（1/2/3）
     */
    public static void requireValid(String no, int expectType, String label) {
        if (no == null || no.trim().isEmpty()) {
            throw new IllegalArgumentException(label + "不能为空");
        }
        Integer type = typeOf(no);
        if (type == null) {
            throw new IllegalArgumentException(label + "格式应为「4位年份+身份码+5位序号」，例如 2026"
                    + expectType + "00001");
        }
        if (type != expectType) {
            String expectName = switch (expectType) {
                case TYPE_STUDENT -> "学生（身份码 1）";
                case TYPE_TEACHER -> "教师（身份码 2）";
                default -> "管理员（身份码 3）";
            };
            throw new IllegalArgumentException(label + "身份码应为 " + expectType + "，即" + expectName + "账号");
        }
    }
}
