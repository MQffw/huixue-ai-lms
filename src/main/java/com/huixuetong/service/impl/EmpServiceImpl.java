package com.huixuetong.service.impl;

import com.huixuetong.ai.cache.AiAnswerCache;
import com.huixuetong.mapper.EmpMapper;
import com.huixuetong.pojo.*;
import com.huixuetong.service.EmpService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmpServiceImpl implements EmpService {

    /** 手机号格式：1 开头，第二位 3-9，共 11 位数字 */
    private static final String PHONE_REGEX = "^1[3-9]\\d{9}$";

    /** 新增员工未指定密码时的默认密码，与表结构 DEFAULT '123456' 保持一致 */
    private static final String DEFAULT_PASSWORD = "123456";
    
    private final EmpMapper empMapper;
    private final AiAnswerCache aiAnswerCache;
    private final PasswordEncoder passwordEncoder;

    @Override
    public PageResult<Emp> page(EmpQueryParam param) {
        Long count = empMapper.count(param);
        List<Emp> rows = empMapper.pageList(param);
        return new PageResult<>(count, rows);
    }
    
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void save(Emp emp) {
        checkEmpNo(emp.getEmpNo(), null);
        // 工号格式：年份 + 身份码（管理员 3 / 教师 2）+ 5 位序号
        int expectType = "ADMIN".equalsIgnoreCase(emp.getRole())
                ? com.huixuetong.utils.AccountNoUtils.TYPE_ADMIN
                : com.huixuetong.utils.AccountNoUtils.TYPE_TEACHER;
        com.huixuetong.utils.AccountNoUtils.requireValid(emp.getEmpNo(), expectType, "工号");
        checkPhone(emp.getPhone(), null);
        // 新增表单不填密码时要给默认值：INSERT 显式写入 NULL 会覆盖表上的 DEFAULT '123456'，
        // 结果这个员工密码为 NULL，登录时校验直接失败
        if (emp.getPassword() == null || emp.getPassword().trim().isEmpty()) {
            emp.setPassword(DEFAULT_PASSWORD);
        }
        // 落库前统一 BCrypt，明文不得入库
        if (!isBcrypt(emp.getPassword())) {
            emp.setPassword(passwordEncoder.encode(emp.getPassword()));
        }
        // 管理员代设的初始密码，首次登录必须修改
        emp.setMustChangePassword(1);
        try {
            emp.setCreateTime(LocalDateTime.now());
            emp.setUpdateTime(LocalDateTime.now());
            empMapper.insert(emp);
            log.info("新增员工成功: id={}, empNo={}", emp.getId(), emp.getEmpNo());
            aiAnswerCache.clear();
        } catch (Exception e) {
            log.error("新增员工失败: empNo={}", emp.getEmpNo(), e);
            throw e;
        }
    }
    
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(List<Integer> ids) {
        try {
            int count = empMapper.deleteByIds(ids);
            log.info("批量删除员工成功: count={}", count);
            aiAnswerCache.clear();
        } catch (Exception e) {
            log.error("批量删除员工失败: count={}", ids.size(), e);
            throw e;
        }
    }
    
    @Override
    public Emp getInfo(Integer id) {
        return empMapper.getById(id);
    }
    
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Emp emp) {
        checkEmpNo(emp.getEmpNo(), emp.getId());
        int expectTypeU = "ADMIN".equalsIgnoreCase(emp.getRole())
                ? com.huixuetong.utils.AccountNoUtils.TYPE_ADMIN
                : com.huixuetong.utils.AccountNoUtils.TYPE_TEACHER;
        com.huixuetong.utils.AccountNoUtils.requireValid(emp.getEmpNo(), expectTypeU, "工号");
        // 不传手机号表示不改；传了就必须是完整的 11 位号码（脱敏号会在 checkPhone 里被拒）
        if (emp.getPhone() != null) {
            checkPhone(emp.getPhone(), emp.getId());
        }
        // 密码留空表示不修改，否则会把原密码清掉
        if (emp.getPassword() != null && emp.getPassword().trim().isEmpty()) {
            emp.setPassword(null);
        } else if (emp.getPassword() != null && !isBcrypt(emp.getPassword())) {
            emp.setPassword(passwordEncoder.encode(emp.getPassword()));
        }
        try {
            emp.setUpdateTime(LocalDateTime.now());
            empMapper.updateById(emp);
            log.info("修改员工成功: id={}, empNo={}", emp.getId(), emp.getEmpNo());
            aiAnswerCache.clear();
        } catch (Exception e) {
            log.error("修改员工失败: id={}", emp.getId(), e);
            throw e;
        }
    }
    
    @Override
    public List<Emp> findAll() {
        return empMapper.findAll();
    }

    private boolean isBcrypt(String pwd) {
        return pwd.startsWith("$2a$") || pwd.startsWith("$2b$") || pwd.startsWith("$2y$");
    }

    /**
     * 工号校验：非空 + 唯一
     * 数据库上有 uk_emp_no 唯一索引，但直接撞索引只会返回一句"xxx已存在"，
     * 提前查一次好给出可读的提示
     *
     * @param selfId 修改时传自己的 id（查重排除自己），新增传 null
     */
    private void checkEmpNo(String empNo, Integer selfId) {
        if (empNo == null || empNo.trim().isEmpty()) {
            throw new IllegalArgumentException("工号不能为空");
        }
        String trimmed = empNo.trim();
        Emp exist = empMapper.findByEmpNo(trimmed);
        if (exist != null && !exist.getId().equals(selfId)) {
            throw new IllegalArgumentException("工号 " + trimmed + " 已被占用，请更换后重试");
        }
    }

    /**
     * 手机号校验：格式 + 唯一性
     * 查重用数据库里的真实号码，脱敏只发生在 JSON 输出阶段，不会进到这里
     *
     * @param selfId 修改时传自己的 id（查重排除自己），新增传 null
     */
    private void checkPhone(String phone, Integer selfId) {
        if (phone == null || phone.trim().isEmpty()) {
            throw new IllegalArgumentException("手机号不能为空");
        }
        phone = phone.trim();
        if (phone.contains("*")) {
            throw new IllegalArgumentException("手机号不能使用脱敏后的号码，请填写完整的11位手机号");
        }
        if (!phone.matches(PHONE_REGEX)) {
            throw new IllegalArgumentException("手机号格式不正确，应为1开头的11位数字");
        }
        Emp exist = empMapper.findByPhone(phone);
        if (exist != null && !exist.getId().equals(selfId)) {
            throw new IllegalArgumentException("手机号 " + phone + " 已被其他员工使用，请更换后重试");
        }
    }
}
