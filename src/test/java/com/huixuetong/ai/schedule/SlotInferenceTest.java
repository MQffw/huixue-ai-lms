package com.huixuetong.ai.schedule;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 学时 → 周数 / 单双周大节 / 周次区间 的推断。
 * 管理员只填学时，参数必须自洽：折合学时等于填入学时，周次区间连续且落在学期内。
 */
@DisplayName("学时反推排课参数")
class SlotInferenceTest {

    private static final int TERM_WEEKS = 18;

    private static void assertWindow(SlotInference.Result r) {
        assertTrue(r.weekFrom() >= 1, "起始周不能小于 1");
        assertTrue(r.weekTo() <= TERM_WEEKS, "结束周不能超过学期周数");
        assertEquals(r.teachWeeks(), r.weekTo() - r.weekFrom() + 1, "周次必须连续");
    }

    @Test
    @DisplayName("64 学时 → 16 周、每周 2 大节（全周）")
    void sixtyFour() {
        SlotInference.Result r = SlotInference.of(64, TERM_WEEKS);
        assertEquals(16, r.teachWeeks());
        assertEquals(2, r.slotsOdd());
        assertEquals(2, r.slotsEven());
        assertTrue(r.wholeWeeks());
        assertEquals(64, r.plannedHours());
        assertWindow(r);
    }

    @Test
    @DisplayName("48 学时 → 16 周、单周 2 双周 1")
    void fortyEight() {
        SlotInference.Result r = SlotInference.of(48, TERM_WEEKS);
        assertEquals(16, r.teachWeeks());
        assertEquals(2, r.slotsOdd());
        assertEquals(1, r.slotsEven());
        assertEquals(48, r.plannedHours());
        assertEquals("单周 2 / 双周 1", r.label());
        assertWindow(r);
    }

    @Test
    @DisplayName("80 学时 → 16 周、单周 3 双周 2")
    void eighty() {
        SlotInference.Result r = SlotInference.of(80, TERM_WEEKS);
        assertEquals(16, r.teachWeeks());
        assertEquals(3, r.slotsOdd());
        assertEquals(2, r.slotsEven());
        assertEquals(80, r.plannedHours());
        assertWindow(r);
    }

    @Test
    @DisplayName("36 学时 → 18 周、每周 1 大节（体育这类）")
    void thirtySix() {
        SlotInference.Result r = SlotInference.of(36, TERM_WEEKS);
        assertEquals(18, r.teachWeeks());
        assertEquals(1, r.slotsOdd());
        assertEquals(1, r.slotsEven());
        assertEquals(36, r.plannedHours());
        assertWindow(r);
    }

    @Test
    @DisplayName("16 学时 → 隔周一次，双周为 0，起点落在奇数周")
    void sixteen() {
        SlotInference.Result r = SlotInference.of(16, TERM_WEEKS);
        assertEquals(16, r.teachWeeks());
        assertEquals(1, r.slotsOdd());
        assertEquals(0, r.slotsEven());
        assertEquals(16, r.plannedHours());
        assertEquals("单周", r.label());
        assertEquals(1, r.weekFrom() % 2, "单周课的起点必须是奇数周");
        assertWindow(r);
    }

    @Test
    @DisplayName("8 学时 → 周数自动缩短到 8 周")
    void eight() {
        SlotInference.Result r = SlotInference.of(8, TERM_WEEKS);
        assertEquals(8, r.teachWeeks());
        assertEquals(1, r.slotsOdd());
        assertEquals(0, r.slotsEven());
        assertEquals(8, r.plannedHours());
        assertWindow(r);
    }

    @Test
    @DisplayName("40 学时 → 10 周、每周 2 大节（凑不整时自动缩短周数）")
    void forty() {
        SlotInference.Result r = SlotInference.of(40, TERM_WEEKS);
        assertEquals(10, r.teachWeeks());
        assertEquals(2, r.slotsOdd());
        assertEquals(2, r.slotsEven());
        assertEquals(40, r.plannedHours());
        assertWindow(r);
    }

    @Test
    @DisplayName("学时为空按每周 1 大节兜底，不抛异常")
    void emptyHours() {
        SlotInference.Result r = SlotInference.of(null, TERM_WEEKS);
        assertEquals(16, r.teachWeeks());
        assertEquals(1, r.slotsOdd());
        assertEquals(1, r.slotsEven());
        assertWindow(r);
    }

    @Test
    @DisplayName("凑不整的学时（47）仍给出最近半档，差额可被核对发现")
    void notRepresentable() {
        SlotInference.Result r = SlotInference.of(47, TERM_WEEKS);
        assertTrue(r.plannedHours() != 47, "47 学时不整除，应留差额供核对提示");
        assertTrue(Math.abs(r.plannedHours() - 47) <= 4);
        assertWindow(r);
    }

    @Test
    @DisplayName("起点随机但在范围内，且同一随机种子结果稳定")
    void startWeekIsRandomButStable() {
        int distinct = 0;
        int previous = -1;
        for (int clazz = 1; clazz <= 20; clazz++) {
            SlotInference.Result first = SlotInference.of(40, TERM_WEEKS, clazz);
            SlotInference.Result again = SlotInference.of(40, TERM_WEEKS, clazz);
            assertEquals(first, again, "同一班级同一课程必须得到同一区间（预览与落库一致）");
            assertWindow(first);
            if (previous >= 0 && first.weekFrom() != previous) {
                distinct++;
            }
            previous = first.weekFrom();
        }
        assertTrue(distinct > 0, "不同课程应能落到不同的起始周");
    }

    @Test
    @DisplayName("课长超过学期时，区间从第 1 周开始且刚好铺满")
    void spanCoversWholeTerm() {
        SlotInference.Result r = SlotInference.of(72, TERM_WEEKS, 7L);
        assertEquals(18, r.teachWeeks());
        assertEquals(1, r.weekFrom());
        assertEquals(18, r.weekTo());
    }
}
