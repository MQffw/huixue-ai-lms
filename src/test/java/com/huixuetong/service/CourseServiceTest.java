package com.huixuetong.service;

import com.huixuetong.ai.cache.AiAnswerCache;
import com.huixuetong.mapper.CourseMapper;
import com.huixuetong.mapper.CourseScheduleMapper;
import com.huixuetong.pojo.Course;
import com.huixuetong.pojo.PageResult;
import com.huixuetong.service.impl.CourseServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

/**
 * 课程 Service 单元测试（含级联删除）
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("课程服务（级联删除）")
class CourseServiceTest {

    @InjectMocks
    private CourseServiceImpl courseService;

    @Mock
    private CourseMapper courseMapper;

    @Mock
    private CourseScheduleMapper courseScheduleMapper;

    @Mock
    private AiAnswerCache aiAnswerCache;

    private Course testCourse;

    @BeforeEach
    void setUp() {
        testCourse = new Course();
        testCourse.setName("Java基础");
        testCourse.setSubject(1);
        testCourse.setHours(80);
    }

    // ==================== CRUD ====================

    @Test @DisplayName("分页查询")
    void page() {
        when(courseMapper.count(null, null)).thenReturn(1L);
        when(courseMapper.pageList(null, null, 0, 10)).thenReturn(List.of(testCourse));

        PageResult<Course> result = courseService.page(null, null, 1, 10);

        assertNotNull(result);
        assertEquals(1, result.getTotal());
        assertEquals(1, result.getRows().size());
    }

    @Test @DisplayName("新增课程")
    void add() {
        when(courseMapper.insert(any())).thenReturn(1);
        assertDoesNotThrow(() -> courseService.add(testCourse));
        verify(courseMapper).insert(any());
    }

    @Test @DisplayName("更新课程")
    void update() {
        when(courseMapper.update(any())).thenReturn(1);
        assertDoesNotThrow(() -> courseService.update(testCourse));
        verify(courseMapper).update(any());
    }

    // ==================== 删除保护（不再级联清空他人排课） ====================

    @Test @DisplayName("删除被排课引用的课程 → 拒绝，且不动任何排课")
    void deleteById_refuseWhenScheduled() {
        when(courseScheduleMapper.countByCourseId(1)).thenReturn(3);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> courseService.deleteById(1));

        assertTrue(ex.getMessage().contains("已被 3 条课表引用"));
        verify(courseScheduleMapper, never()).deleteByCourseId(anyInt());
        verify(courseMapper, never()).deleteById(anyInt());
    }

    @Test @DisplayName("删除未被引用的课程 → 正常删除")
    void deleteById_okWhenNotScheduled() {
        when(courseScheduleMapper.countByCourseId(1)).thenReturn(0);
        when(courseMapper.deleteById(1)).thenReturn(1);

        courseService.deleteById(1);

        verify(courseMapper).deleteById(1);
        verify(courseScheduleMapper, never()).deleteByCourseId(anyInt());
    }

    @Test @DisplayName("批量删除：任一门被引用则整体拒绝")
    void deleteByIds_refuseWhenAnyScheduled() {
        List<Integer> ids = Arrays.asList(1, 2, 3);
        when(courseScheduleMapper.countByCourseId(1)).thenReturn(0);
        when(courseScheduleMapper.countByCourseId(2)).thenReturn(2);

        assertThrows(IllegalArgumentException.class, () -> courseService.deleteByIds(ids));

        verify(courseMapper, never()).deleteByIds(anyList());
    }

    // ==================== 查询 ====================

    @Test @DisplayName("按学科查询")
    void findBySubject() {
        when(courseMapper.findBySubject(1)).thenReturn(List.of(testCourse));
        List<Course> list = courseService.findBySubject(1);
        assertEquals(1, list.size());
    }

    @Test @DisplayName("列出全部")
    void listAll() {
        when(courseMapper.findAll()).thenReturn(List.of(testCourse));
        List<Course> list = courseService.listAll();
        assertEquals(1, list.size());
    }
}
