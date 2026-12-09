import { createRouter, createWebHistory } from 'vue-router';

/**
 * 路由角色约定（A4）：
 *   ADMIN   —— 系统管理 / AI 配置 / 数据统计
 *   TEACHER —— 教学管理 / 成绩管理
 *   STUDENT —— 学业查询 / 教学评价（B1 逐步补齐）
 * 公共页面（首页、AI 助手）不限制角色。
 */
const routes = [
  {
    path: '/',
    component: () => import('@/views/layout/index.vue'),
    redirect: '/index',
    children: [
      { path: '/index', component: () => import('@/views/index/index.vue') },
      { path: '/ai', component: () => import('@/views/ai/index.vue') },

      // ===== 管理员 =====
      { path: '/emp', component: () => import('@/views/emp/index.vue'), meta: { roles: ['ADMIN'] } },
      { path: '/stu', component: () => import('@/views/stu/index.vue'), meta: { roles: ['ADMIN'] } },
      { path: '/clazz', component: () => import('@/views/clazz/index.vue'), meta: { roles: ['ADMIN'] } },
      { path: '/knowledge', component: () => import('@/views/knowledge/index.vue'), meta: { roles: ['ADMIN'] } },
      { path: '/ai-stats', component: () => import('@/views/aiStats/index.vue'), meta: { roles: ['ADMIN'] } },
      { path: '/ai-logs', component: () => import('@/views/aiLog/index.vue'), meta: { roles: ['ADMIN'] } },
      { path: '/stats', component: () => import('@/views/stats/index.vue'), meta: { roles: ['ADMIN'] } },
      { path: '/log', component: () => import('@/views/log/index.vue'), meta: { roles: ['ADMIN'] } },
      { path: '/ai-models', component: () => import('@/views/aiModels/index.vue'), meta: { roles: ['ADMIN'] } },
      { path: '/program', component: () => import('@/views/program/index.vue'), meta: { roles: ['ADMIN'] } },
      { path: '/room', component: () => import('@/views/room/index.vue'), meta: { roles: ['ADMIN'] } },
      { path: '/teacher-timetable', component: () => import('@/views/teacher-timetable/index.vue'), meta: { roles: ['ADMIN', 'TEACHER'] } },
      { path: '/schedule-plan', component: () => import('@/views/schedule-plan/index.vue'), meta: { roles: ['ADMIN'] } },

      // ===== 教师 =====
      { path: '/course', component: () => import('@/views/course/index.vue'), meta: { roles: ['TEACHER'] } },
      { path: '/schedule', component: () => import('@/views/schedule/index.vue'), meta: { roles: ['TEACHER'] } },
      { path: '/attendance', component: () => import('@/views/attendance/index.vue'), meta: { roles: ['TEACHER'] } },
      { path: '/score', component: () => import('@/views/score/index.vue'), meta: { roles: ['TEACHER'] } },
      { path: '/leave', component: () => import('@/views/leave/index.vue'), meta: { roles: ['TEACHER'] } },
      { path: '/warning', component: () => import('@/views/warning/index.vue'), meta: { roles: ['TEACHER', 'ADMIN'] } },
      { path: '/evaluation-analysis', component: () => import('@/views/evaluation-analysis/index.vue'), meta: { roles: ['TEACHER', 'ADMIN'] } },
      { path: '/study-report', component: () => import('@/views/study-report/index.vue'), meta: { roles: ['TEACHER'] } },
      { path: '/score/ledger', component: () => import('@/views/score/ledger.vue'), meta: { roles: ['TEACHER'] } },

      // ===== 学生 =====
      { path: '/student/program', component: () => import('@/views/student/program.vue'), meta: { roles: ['STUDENT'] } },
      { path: '/student/scores', component: () => import('@/views/student/scores.vue'), meta: { roles: ['STUDENT'] } },
      { path: '/student/attendance', component: () => import('@/views/student/attendance.vue'), meta: { roles: ['STUDENT'] } },
      { path: '/student/schedule', component: () => import('@/views/student/schedule.vue'), meta: { roles: ['STUDENT'] } },
      { path: '/student/leave', component: () => import('@/views/student/leave.vue'), meta: { roles: ['STUDENT'] } },
      { path: '/student/evaluation', component: () => import('@/views/student/evaluation.vue'), meta: { roles: ['STUDENT'] } },
      { path: '/student/warning', component: () => import('@/views/student/warning.vue'), meta: { roles: ['STUDENT'] } },

      { path: '/403', component: () => import('@/views/error/403.vue') }
    ]
  },
  { path: '/login', component: () => import('@/views/login/index.vue') },
  { path: '/force-password', component: () => import('@/views/login/force-password.vue') }
];

const router = createRouter({
  history: createWebHistory(),
  routes,
});

const readUser = () => {
  try {
    return JSON.parse(localStorage.getItem('loginUser'));
  } catch {
    return null;
  }
};

/** 登录后的默认落地页：统一进综合首页（横幅 + 角色概览图表），不再单独跳学生中转页 */
export const homePathOf = () => '/index';

router.beforeEach((to, from, next) => {
  if (to.path === '/login') {
    next();
    return;
  }

  const loginUser = readUser();
  if (!loginUser || !loginUser.token) {
    next('/login');
    return;
  }

  // 被管理员重置过密码的账号，只能停留在强制改密页
  if (loginUser.mustChangePassword && to.path !== '/force-password') {
    next('/force-password');
    return;
  }
  if (!loginUser.mustChangePassword && to.path === '/force-password') {
    next(homePathOf(loginUser.role));
    return;
  }

  const allowRoles = to.meta && to.meta.roles;
  if (allowRoles && !allowRoles.includes(loginUser.role)) {
    next('/403');
    return;
  }

  next();
});

export default router;
