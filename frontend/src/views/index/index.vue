<script setup>
import { ref, computed, onMounted } from 'vue'
import { TrendCharts } from '@element-plus/icons-vue'
import Chart from '@/components/Chart.vue'
import { getLoginUser } from '@/utils/auth'
import { C, grid, catAxis, valAxis, markLineValue, MUTED } from '@/utils/echarts-theme'
import { myTimetableApi, termsApi } from '@/api/teacherTimetable'
import { listExamsApi } from '@/api/exam'
import { queryExamStatsApi } from '@/api/score'
import { listWarningsApi } from '@/api/warning'
import { getMyScoresApi, getMyAttendanceApi } from '@/api/me'
import { queryStudentCountDataApi, queryEmpJobDataApi } from '@/api/report'

const loginName = ref('')

onMounted(() => {
  const loginUser = getLoginUser()
  if (loginUser) {
    loginName.value = loginUser.name
    role.value = loginUser.role || ''
    if (role.value === 'TEACHER') loadTeacherOverview()
    if (role.value === 'STUDENT') loadStudentOverview()
    if (role.value === 'ADMIN') loadAdminReport()
  }
})

// ===== 教师端「教学概览」（复用现有接口，前端聚合）=====
const teacherData = ref(null)

const loadTeacherOverview = async () => {
  const [termRes, ttRes, warnRes, examRes] = await Promise.all([
    termsApi().catch(() => null),
    myTimetableApi({}).catch(() => null),
    listWarningsApi().catch(() => null),
    listExamsApi().catch(() => null)
  ])
  const out = { weekLoad: [], peak: 0, total: 0, warnPie: [], examAvg: [] }

  // 1) 我的周课次分布（整学期，来自课表 summary.weekLoad）
  const tt = ttRes && ttRes.code ? ttRes.data : null
  if (tt?.summary?.weekLoad) {
    const wl = Object.entries(tt.summary.weekLoad)
      .map(([w, c]) => ({ week: Number(w), cnt: c }))
      .sort((a, b) => a.week - b.week)
    out.weekLoad = wl
    out.peak = tt.summary.peakWeekly || 0
    out.total = tt.summary.sessionCount || 0
  }

  // 2) 我班预警处理状态
  const warns = warnRes && warnRes.code ? warnRes.data || [] : []
  const cnt = { 0: 0, 1: 0, 2: 0 }
  warns.forEach(w => { cnt[w.status] = (cnt[w.status] || 0) + 1 })
  out.warnPie = [
    { name: '未处理', value: cnt[0] || 0 },
    { name: '已处理', value: cnt[1] || 0 },
    { name: '已忽略', value: cnt[2] || 0 }
  ]

  // 3) 我任教考试均分对比：可见考试里有不少不是本人课程（统计会 403），
  //    因此放宽到最近 24 场逐个查统计，过滤后有数据的取最近 8 场展示
  const exams = examRes && examRes.code ? examRes.data || [] : []
  const sorted = exams
    .slice()
    .sort((a, b) => String(b.examDate || b.examTime || '').localeCompare(String(a.examDate || a.examTime || '')))
    .slice(0, 24)
  const stats = await Promise.all(sorted.map(e => queryExamStatsApi(e.id).catch(() => null)))
  out.examAvg = sorted
    .map((e, i) => {
      const s = stats[i] && stats[i].code === 1 ? stats[i].data : null
      const avg = s ? Number(s.avgScore || 0) : 0
      return { name: e.name || e.examName || `考试#${e.id}`, avg: avg > 0 ? Math.round(avg * 10) / 10 : null }
    })
    .filter(x => x.avg != null)
    .slice(0, 8)

  teacherData.value = out
}

const teacherWeekOption = computed(() => {
  const rows = teacherData.value?.weekLoad || []
  return {
    color: [C.blue],
    tooltip: { trigger: 'axis', valueFormatter: v => v + ' 次课' },
    grid: grid({ top: 30 }),
    xAxis: catAxis(rows.map(r => `第${r.week}周`), { axisLabel: { fontSize: 10, interval: 1 } }),
    yAxis: valAxis(),
    series: [{
      type: 'bar', barWidth: '55%', data: rows.map(r => r.cnt),
      itemStyle: { color: C.blue, borderRadius: [4, 4, 0, 0] },
      markLine: teacherData.value?.peak > 12 ? {
        silent: true, symbol: 'none', lineStyle: { color: C.orange, type: 'dashed' },
        data: [{ yAxis: 12, label: { formatter: '软上限 12', fontSize: 10, color: C.orange } }]
      } : undefined
    }]
  }
})

const teacherWarnOption = computed(() => {
  const rows = teacherData.value?.warnPie || []
  const total = rows.reduce((s, r) => s + r.value, 0)
  if (!total) return { title: { text: '暂无预警数据', left: 'center', top: 'center', textStyle: { fontSize: 12, color: MUTED } }, series: [] }
  return {
    color: [C.red, C.teal, MUTED],
    tooltip: { trigger: 'item', formatter: '{b}：{c} 条（{d}%）' },
    legend: { bottom: 0, itemWidth: 8, itemHeight: 8, textStyle: { fontSize: 11, color: '#6b7280' } },
    series: [{
      type: 'pie', radius: ['48%', '68%'], center: ['50%', '44%'],
      label: { formatter: '{b}\n{c}', fontSize: 11, color: '#6b7280', lineHeight: 15 },
      labelLine: { length: 8, length2: 6 },
      itemStyle: { borderColor: '#fff', borderWidth: 2 },
      data: rows.filter(r => r.value > 0)
    }]
  }
})

const teacherExamOption = computed(() => {
  const rows = teacherData.value?.examAvg || []
  return {
    color: [C.red],
    tooltip: { trigger: 'axis', valueFormatter: v => '均分 ' + v },
    grid: grid({ top: 30, bottom: 10 }),
    xAxis: catAxis(rows.map(r => r.name), { axisLabel: { fontSize: 10, interval: 0, rotate: 24, formatter: v => v.length > 8 ? v.slice(0, 8) + '…' : v } }),
    yAxis: valAxis({ max: 100 }),
    series: [{
      type: 'bar', barWidth: '48%', data: rows.map(r => r.avg),
      itemStyle: { color: C.red, borderRadius: [4, 4, 0, 0] },
      label: { show: true, position: 'top', fontSize: 10, color: MUTED },
      markLine: markLineValue(60, '及格 60')
    }]
  }
})

// ===== 学生端「我的学业」=====
const studentData = ref(null)

const loadStudentOverview = async () => {
  const [scoreRes, attRes] = await Promise.all([
    getMyScoresApi().catch(() => null),
    getMyAttendanceApi().catch(() => null)
  ])
  const out = { trend: [], attPie: [] }

  const scores = scoreRes && scoreRes.code ? scoreRes.data || [] : []
  out.trend = scores
    .slice()
    .sort((a, b) => (a.examId || 0) - (b.examId || 0))
    .map(s => ({ name: s.examName || `考试#${s.examId}`, score: Number(s.score) }))

  const atts = attRes && attRes.code ? attRes.data || [] : []
  const names = { 1: '正常', 2: '迟到', 3: '早退', 4: '请假', 5: '旷课' }
  const m = {}
  atts.forEach(a => { const k = names[a.status] || '其他'; m[k] = (m[k] || 0) + 1 })
  out.attPie = Object.entries(m).map(([name, value]) => ({ name, value }))

  studentData.value = out
}

const stuTrendOption = computed(() => {
  const rows = studentData.value?.trend || []
  if (!rows.length) return { title: { text: '暂无成绩数据', left: 'center', top: 'center', textStyle: { fontSize: 12, color: MUTED } }, series: [] }
  return {
    color: [C.blue],
    tooltip: { trigger: 'axis', valueFormatter: v => v + ' 分' },
    grid: grid({ top: 30, bottom: 10 }),
    xAxis: catAxis(rows.map(r => r.name), { axisLabel: { fontSize: 10, interval: 0, rotate: 24, formatter: v => v.length > 8 ? v.slice(0, 8) + '…' : v } }),
    yAxis: valAxis({ max: 100 }),
    series: [{
      type: 'line', smooth: true, symbol: 'circle', symbolSize: 6, data: rows.map(r => r.score),
      lineStyle: { width: 2, color: C.blue }, itemStyle: { color: C.blue },
      areaStyle: { color: { type: 'linear', x: 0, y: 0, x2: 0, y2: 1, colorStops: [{ offset: 0, color: 'rgba(59,130,246,0.2)' }, { offset: 1, color: 'rgba(59,130,246,0.02)' }] } },
      markLine: markLineValue(60, '及格 60')
    }]
  }
})

const stuAttOption = computed(() => {
  const rows = studentData.value?.attPie || []
  const total = rows.reduce((s, r) => s + r.value, 0)
  if (!total) return { title: { text: '暂无考勤数据', left: 'center', top: 'center', textStyle: { fontSize: 12, color: MUTED } }, series: [] }
  return {
    color: [C.teal, C.yellow, C.orange, C.purple, C.red],
    tooltip: { trigger: 'item', formatter: '{b}：{c} 次（{d}%）' },
    legend: { bottom: 0, itemWidth: 8, itemHeight: 8, textStyle: { fontSize: 11, color: '#6b7280' } },
    series: [{
      type: 'pie', radius: ['48%', '68%'], center: ['50%', '44%'],
      label: { formatter: '{b}\n{c}', fontSize: 11, color: '#6b7280', lineHeight: 15 },
      labelLine: { length: 8, length2: 6 },
      itemStyle: { borderColor: '#fff', borderWidth: 2 },
      data: rows
    }]
  }
})

// 管理员统计图（原「报表统计」页迁移至此，一行两个）
const adminData = ref({ clazzCount: null, empJob: null })
const loadAdminReport = async () => {
  const [cnt, job] = await Promise.all([queryStudentCountDataApi(), queryEmpJobDataApi()])
  if (cnt.code === 1) adminData.value.clazzCount = cnt.data || {}
  if (job.code === 1) adminData.value.empJob = job.data || {}
}

const clazzCountOption = computed(() => {
  const d = adminData.value.clazzCount
  if (!d?.clazzList?.length) return { title: { text: '暂无数据', left: 'center', top: 'center', textStyle: { fontSize: 12, color: MUTED } }, series: [] }
  return {
    color: [C.blue],
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' }, valueFormatter: v => v + ' 人' },
    grid: grid({ top: 30 }),
    xAxis: valAxis(),
    yAxis: catAxis(d.clazzList, { inverse: true, axisLabel: { color: MUTED, fontSize: 12 } }),
    series: [{
      type: 'bar', barWidth: 14, data: d.dataList,
      itemStyle: { color: C.blue, borderRadius: [0, 4, 4, 0] },
      label: { show: true, position: 'right', fontSize: 11, color: MUTED }
    }]
  }
})

const empJobOption = computed(() => {
  const d = adminData.value.empJob
  if (!d?.jobList?.length) return { title: { text: '暂无数据', left: 'center', top: 'center', textStyle: { fontSize: 12, color: MUTED } }, series: [] }
  return {
    color: [C.teal],
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' }, valueFormatter: v => v + ' 人' },
    grid: grid({ top: 30 }),
    xAxis: valAxis(),
    yAxis: catAxis(d.jobList, { inverse: true, axisLabel: { color: MUTED, fontSize: 12 } }),
    series: [{
      type: 'bar', barWidth: 14, data: d.dataList,
      itemStyle: { color: C.teal, borderRadius: [0, 4, 4, 0] },
      label: { show: true, position: 'right', fontSize: 11, color: MUTED }
    }]
  }
})

// 「功能模块」计数取侧边栏真实业务路由数（与 views/layout MENU_TREE 对应）
const MODULE_COUNTS = { STUDENT: 7, TEACHER: 9, ADMIN: 14 }
const role = ref('')
const moduleCount = computed(() => MODULE_COUNTS[role.value] ?? 0)
</script>

<template>
  <div class="dashboard">
    <!-- 顶部欢迎横幅 -->
    <div class="welcome-banner">
      <div class="banner-text">
        <h1>欢迎回来，{{ loginName }}</h1>
        <p>慧学通智能教学管理系统 — AI 驱动的全业务链教学管理平台</p>
      </div>
      <div class="banner-stats">
        <div class="stat-item">
          <span class="stat-num">{{ moduleCount }}</span>
          <span class="stat-label">功能模块</span>
        </div>
        <div class="stat-item">
          <span class="stat-num">AI</span>
          <span class="stat-label">智能助手</span>
        </div>
        <div class="stat-item">
          <span class="stat-num">28</span>
          <span class="stat-label">数据表</span>
        </div>
      </div>
    </div>

    <!-- 教学概览（教师端） -->
    <div class="section" v-if="role === 'TEACHER'">
      <h3 class="section-title">
        <el-icon><TrendCharts /></el-icon> 教学概览
      </h3>
      <div class="chart-stack">
        <div class="chart-card">
          <div class="chart-title">我的每周课次<span class="chart-sub">整学期共 {{ teacherData?.total || 0 }} 次课，峰值 {{ teacherData?.peak || 0 }}/周</span></div>
          <Chart :option="teacherWeekOption" height="260px" />
        </div>
        <div class="chart-card">
          <div class="chart-title">最近考试均分<span class="chart-sub">虚线为及格线 60</span></div>
          <Chart :option="teacherExamOption" height="260px" />
        </div>
        <div class="chart-card">
          <div class="chart-title">我班学业预警<span class="chart-sub">按处理状态</span></div>
          <Chart :option="teacherWarnOption" height="260px" />
        </div>
      </div>
    </div>

    <!-- 我的学业（学生端） -->
    <div class="section" v-if="role === 'STUDENT'">
      <h3 class="section-title">
        <el-icon><TrendCharts /></el-icon> 我的学业
      </h3>
      <div class="chart-stack">
        <div class="chart-card">
          <div class="chart-title">我的成绩趋势<span class="chart-sub">按考试时间排列，虚线为及格线 60</span></div>
          <Chart :option="stuTrendOption" height="260px" />
        </div>
        <div class="chart-card">
          <div class="chart-title">我的出勤构成<span class="chart-sub">按考勤状态统计</span></div>
          <Chart :option="stuAttOption" height="260px" />
        </div>
      </div>
    </div>

    <!-- 数据统计（管理员，一行两个） -->
    <div class="section" v-if="role === 'ADMIN'">
      <h3 class="section-title">
        <el-icon><TrendCharts /></el-icon> 数据统计
      </h3>
      <div class="chart-grid">
        <div class="chart-card">
          <div class="chart-title">班级人数统计</div>
          <Chart :option="clazzCountOption" height="240px" />
        </div>
        <div class="chart-card">
          <div class="chart-title">教师职位分布</div>
          <Chart :option="empJobOption" height="240px" />
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.dashboard {
  height: calc(100vh - 64px);
  overflow-y: auto;
  padding: 28px;
  background: #f8f9fa;
  position: relative;
}

/* 背景彩色光斑 - 呼应登录页 */
.dashboard::before {
  content: '';
  position: fixed;
  top: 20%;
  left: -10%;
  width: 500px;
  height: 500px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(230, 0, 18, 0.06) 0%, transparent 70%);
  pointer-events: none;
  z-index: 0;
}

.dashboard::after {
  content: '';
  position: fixed;
  bottom: 10%;
  right: -5%;
  width: 400px;
  height: 400px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(63, 81, 181, 0.06) 0%, transparent 70%);
  pointer-events: none;
  z-index: 0;
}

.dashboard::-webkit-scrollbar {
  width: 6px;
}

.dashboard::-webkit-scrollbar-thumb {
  background: #c0c4cc;
  border-radius: 3px;
}

/* 欢迎横幅：白底 + 红色装饰 */
.welcome-banner {
  background: white;
  border-radius: 16px;
  padding: 28px 32px;
  margin-bottom: 28px;
  border: 1px solid #f0f0f0;
  position: relative;
  overflow: hidden;
  z-index: 1;
  box-shadow: 0 4px 20px rgba(0, 0, 0, 0.04);
  display: flex;
  justify-content: space-between;
  align-items: center;
}


.banner-text h1 {
  font-size: 24px;
  font-weight: 700;
  color: #1a1a1a;
  margin: 0 0 8px;
}

.banner-text p {
  color: rgba(0,0,0,0.5);
  margin: 0;
  font-size: 14px;
}

.banner-stats {
  display: flex;
  gap: 36px;
  margin-top: 20px;
}

.stat-item {
  text-align: center;
}

.stat-num {
  font-size: 38px;
  font-weight: 800;
  color: #E60012;
  line-height: 1;
}

.stat-label {
  font-size: 14px;
  font-weight: 600;
  color: rgba(0,0,0,0.45);
  margin-top: 6px;
}

/* 分区标题 */
.section {
  margin-bottom: 28px;
  position: relative;
  z-index: 1;
}

.section-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 16px;
  font-weight: 600;
  color: #1a1a1a;
  margin: 0 0 16px;
  padding-left: 10px;
  border-left: 3px solid #E60012;
}

.section-title .el-icon {
  color: #E60012;
}

/* 首页概览图表：一张一行，向下排列 */
.chart-stack {
  display: flex;
  flex-direction: column;
  gap: 14px;
  position: relative;
  z-index: 1;
}

.chart-card {
  background: white;
  border-radius: 12px;
  border: 1px solid #eee;
  padding: 16px 18px 10px;
  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.03);
  min-width: 0;
}

.chart-title {
  font-size: 13px;
  font-weight: 600;
  color: #1a1a1a;
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 6px;
}

.chart-sub {
  font-size: 11px;
  font-weight: 400;
  color: #999;
}

/* 管理员统计图：一行两个 */
.chart-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 14px;
  position: relative;
  z-index: 1;
}

/* 响应式 */
@media (max-width: 1000px) {
  .chart-grid {
    grid-template-columns: 1fr;
  }
}
</style>
