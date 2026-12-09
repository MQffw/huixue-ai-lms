package com.huixuetong.service;

import com.huixuetong.pojo.ClazzCountOption;
import com.huixuetong.pojo.JobOption;

public interface ReportService {
    //统计员工职位人数
    JobOption getEmpJobData();

    //统计班级人数
    ClazzCountOption getStudentCountData();
}
