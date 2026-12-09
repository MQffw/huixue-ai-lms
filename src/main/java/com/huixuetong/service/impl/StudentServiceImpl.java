package com.huixuetong.service.impl;

import com.huixuetong.ai.cache.AiAnswerCache;
import com.huixuetong.mapper.StudentMapper;
import com.huixuetong.pojo.Student;
import com.huixuetong.pojo.StudentQueryParam;
import com.huixuetong.pojo.PageResult;
import com.huixuetong.service.StudentService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
public class StudentServiceImpl implements StudentService {
    
    @Autowired
    private StudentMapper studentMapper;

    @Autowired
    private AiAnswerCache aiAnswerCache;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Value("${hxt.password.default:123456}")
    private String defaultPassword;
    
    @Override
    public PageResult<Student> page(StudentQueryParam param) {
        Long count = studentMapper.count(param);
        List<Student> rows = studentMapper.pageList(param);
        return new PageResult<>(count, rows);
    }
    
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteByIds(List<Integer> ids) {
        try {
            int count = studentMapper.deleteByIds(ids);
            log.info("批量删除学员成功: count={}", count);
            aiAnswerCache.clear();
        } catch (Exception e) {
            log.error("批量删除学员失败: count={}", ids.size(), e);
            throw e;
        }
    }
    
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void add(Student student) {
        try {
            // 学号即账号：未填则按「年份+1+5位序号」自动生成，填了则校验格式与身份码
            if (student.getNo() == null || student.getNo().trim().isEmpty()) {
                String prefix = com.huixuetong.utils.AccountNoUtils.prefixOf(com.huixuetong.utils.AccountNoUtils.TYPE_STUDENT);
                int next = studentMapper.maxAccountSeq(prefix) + 1;
                student.setNo(com.huixuetong.utils.AccountNoUtils.build(
                        com.huixuetong.utils.AccountNoUtils.TYPE_STUDENT, next));
            } else {
                com.huixuetong.utils.AccountNoUtils.requireValid(
                        student.getNo(), com.huixuetong.utils.AccountNoUtils.TYPE_STUDENT, "学号");
            }
            // 学号即账号，初始密码由系统代设，首次登录必须修改
            student.setPassword(passwordEncoder.encode(defaultPassword));
            student.setMustChangePassword(1);
            student.setCreateTime(LocalDateTime.now());
            student.setUpdateTime(LocalDateTime.now());
            studentMapper.insert(student);
            log.info("新增学员成功: id={}, name={}", student.getId(), student.getName());
            aiAnswerCache.clear();
        } catch (Exception e) {
            log.error("新增学员失败: {}", student.getName(), e);
            throw e;
        }
    }
    
    @Override
    public Student getById(Integer id) {
        return studentMapper.getById(id);
    }
    
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Student student) {
        try {
            student.setUpdateTime(LocalDateTime.now());
            studentMapper.updateById(student);
            log.info("修改学员成功: id={}, name={}", student.getId(), student.getName());
            aiAnswerCache.clear();
        } catch (Exception e) {
            log.error("修改学员失败: id={}", student.getId(), e);
            throw e;
        }
    }

    @Override
    public List<Student> listAll() {
        return studentMapper.findAll();
    }
}
