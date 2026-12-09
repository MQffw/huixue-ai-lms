<script setup>
import { onHeaderDragend } from '@/utils/elTable'
import { ref, onMounted, computed } from 'vue'
import {
  queryPageApi, addApi, updateApi, deleteApi, queryInfoApi,
  queryCoursesApi, addCourseApi, updateCourseApi, deleteCourseApi
} from '@/api/program'
import { queryAllApi as queryAllCourseApi } from '@/api/course'
import { ElMessage, ElMessageBox } from 'element-plus'

const typeMap = { 1: '必修', 2: '选修', 3: '实践' }

const tableData = ref([])
const pagination = ref({ currentPage: 1, pageSize: 10, total: 0 })
const searchForm = ref({ name: '', major: '', grade: null })

const rowIndex = (i) => (pagination.value.currentPage - 1) * pagination.value.pageSize + i + 1

const queryPage = () => {
  queryPageApi({
    page: pagination.value.currentPage,
    pageSize: pagination.value.pageSize,
    name: searchForm.value.name || undefined,
    major: searchForm.value.major || undefined,
    grade: searchForm.value.grade || undefined
  }).then(r => {
    if (r.code) {
      tableData.value = r.data.rows
      pagination.value.total = r.data.total
    }
  })
}
const clear = () => { searchForm.value = { name: '', major: '', grade: null }; queryPage() }

// ===== 方案弹窗 =====
const programDialog = ref(false)
const programFormRef = ref()
const program = ref({ id: null, name: '', major: '', grade: new Date().getFullYear(), termCount: 8, totalCredit: 0 })
const programRules = {
  name: [{ required: true, message: '方案名称必填', trigger: 'blur' }],
  major: [{ required: true, message: '专业必填', trigger: 'blur' }],
  grade: [{ required: true, message: '年级必填', trigger: 'change' }]
}
const addProgram = () => {
  program.value = { id: null, name: '', major: '', grade: new Date().getFullYear(), termCount: 8, totalCredit: 0 }
  programDialog.value = true
}
const editProgram = async (row) => {
  const r = await queryInfoApi(row.id)
  if (r.code) { program.value = { ...r.data }; programDialog.value = true }
}
const saveProgram = async (formRef) => {
  await formRef.validate(async (ok) => {
    if (!ok) return
    const r = program.value.id ? await updateApi(program.value) : await addApi(program.value)
    if (r.code) {
      ElMessage.success('保存成功')
      programDialog.value = false
      queryPage()
    } else {
      ElMessage.error(r.msg || '保存失败')
    }
  })
}
const delProgram = (row) => {
  ElMessageBox.confirm(`确定删除方案「${row.name}」吗？已绑定班级的方案无法删除。`, '删除方案', { type: 'warning' })
    .then(async () => {
      const r = await deleteApi(row.id)
      if (r.code) { ElMessage.success('已删除'); queryPage() } else { ElMessage.error(r.msg || '删除失败') }
    }).catch(() => {})
}

// ===== 方案课程（抽屉） =====
const drawer = ref(false)
const defaultOpen = ref([])
const currentProgram = ref(null)
const courseRows = ref([])
const allCourses = ref([])
const courseDialog = ref(false)
const courseForm = ref({ id: null, courseId: null, termNo: 1, courseType: 1, credit: 2, hours: 32 })

const openCourses = async (row) => {
  currentProgram.value = row
  drawer.value = true
  await loadCourses()
  const r = await queryAllCourseApi()
  if (r.code) allCourses.value = r.data
}
const loadCourses = async () => {
  const r = await queryCoursesApi(currentProgram.value.id)
  if (r.code) {
    courseRows.value = r.data
    if (!defaultOpen.value.length && courseRows.value.length) {
      defaultOpen.value = [courseRows.value[0].termNo || 1]
    }
  }
}
const grouped = computed(() => {
  const map = {}
  courseRows.value.forEach(c => {
    const t = c.termNo || 1
    if (!map[t]) map[t] = []
    map[t].push(c)
  })
  return Object.keys(map).sort((a, b) => a - b).map(t => ({ termNo: Number(t), list: map[t] }))
})
const totalCredit = computed(() => courseRows.value.reduce((s, c) => s + Number(c.credit || 0), 0))

const addCourse = () => {
  courseForm.value = { id: null, courseId: null, termNo: 1, courseType: 1, credit: 2, hours: 32 }
  courseDialog.value = true
}
const editCourse = (row) => {
  courseForm.value = { ...row }
  courseDialog.value = true
}
const saveCourse = async () => {
  if (!courseForm.value.courseId) return ElMessage.warning('请选择课程')
  const pid = currentProgram.value.id
  const r = courseForm.value.id
    ? await updateCourseApi(pid, courseForm.value.id, courseForm.value)
    : await addCourseApi(pid, courseForm.value)
  if (r.code) {
    ElMessage.success('保存成功')
    courseDialog.value = false
    await loadCourses()
    queryPage()
  } else {
    ElMessage.error(r.msg || '保存失败')
  }
}
const delCourse = (row) => {
  ElMessageBox.confirm(`确定从方案中移除「${row.courseName}」吗？`, '移除课程', { type: 'warning' })
    .then(async () => {
      const r = await deleteCourseApi(currentProgram.value.id, row.id)
      if (r.code) { ElMessage.success('已移除'); await loadCourses(); queryPage() } else { ElMessage.error(r.msg) }
    }).catch(() => {})
}

onMounted(queryPage)
</script>

<template>
  <div class="page-container">
    <div class="page-header-bar">
      <div class="page-title-group" style="flex-direction: column; align-items: flex-start; gap: 2px">
        <h2><span class="title-accent"></span>培养方案</h2>
        <div class="page-subtitle">按「专业 + 年级」制定，多个班共用一个方案；班级在「班级管理」里绑定</div>
      </div>
      <div class="head-actions">
        <el-button class="btn-add" @click="addProgram">+ 新增方案</el-button>
      </div>
    </div>

    <!-- 条件搜索表单 -->
    <div class="filter-card">
      <el-form :inline="true" :model="searchForm">
        <el-form-item label="方案名称">
          <el-input v-model="searchForm.name" placeholder="按名称搜索" clearable style="width: 180px" />
        </el-form-item>
        <el-form-item label="专业">
          <el-input v-model="searchForm.major" placeholder="专业" clearable style="width: 140px" />
        </el-form-item>
        <el-form-item label="年级">
          <el-input-number v-model="searchForm.grade" :min="2000" :max="2100" controls-position="right" style="width: 120px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="pagination.currentPage = 1; queryPage()">查询</el-button>
          <el-button type="danger" @click="clear">清空</el-button>
        </el-form-item>
      </el-form>
    </div>

    <!-- 列表展示 -->
    <div class="table-card">
      <el-table :data="tableData" border stripe @header-dragend="onHeaderDragend">
        <el-table-column type="index" label="序号" width="60" align="center" :index="rowIndex" />
        <el-table-column prop="name" label="方案名称" min-width="220" show-overflow-tooltip />
        <el-table-column prop="major" label="专业" width="140" />
        <el-table-column prop="grade" label="年级" width="80" align="center" />
        <el-table-column prop="termCount" label="学期数" width="80" align="center" />
        <el-table-column prop="totalCredit" label="总学分" width="90" align="center" />
        <el-table-column prop="courseCount" label="课程数" width="90" align="center" />
        <el-table-column prop="clazzCount" label="已绑定班级" width="110" align="center" />
        <el-table-column prop="version" label="版本" width="70" align="center" />
        <el-table-column label="操作" width="240" align="center" fixed="right">
          <template #default="{ row }">
            <el-button size="small" type="primary" @click="openCourses(row)">维护课程</el-button>
            <el-button size="small" class="btn-edit" @click="editProgram(row)">编辑</el-button>
            <el-button size="small" type="danger" @click="delProgram(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-pagination
      style="margin-top: 16px; justify-content: flex-end"
      background layout="total, sizes, prev, pager, next, jumper"
      :page-sizes="[5, 10, 20, 50]"
      :total="pagination.total"
      v-model:current-page="pagination.currentPage"
      v-model:page-size="pagination.pageSize"
      @current-change="queryPage" @size-change="queryPage" />

    <!-- 方案表单 -->
    <el-dialog v-model="programDialog" :title="program.id ? '编辑培养方案' : '新增培养方案'" width="520px">
      <el-form :model="program" :rules="programRules" ref="programFormRef" label-width="100px">
        <el-form-item label="方案名称" prop="name">
          <el-input v-model="program.name" placeholder="如 计算机科学与技术2023级培养方案" />
        </el-form-item>
        <el-form-item label="专业" prop="major">
          <el-input v-model="program.major" placeholder="如 计算机科学与技术" />
        </el-form-item>
        <el-form-item label="年级" prop="grade">
          <el-input-number v-model="program.grade" :min="2000" :max="2100" controls-position="right" />
        </el-form-item>
        <el-form-item label="学期数">
          <el-input-number v-model="program.termCount" :min="1" :max="12" controls-position="right" />
          <span class="hint">本科一般 8，三年制高职 6</span>
        </el-form-item>
        <el-form-item label="总学分">
          <el-input-number v-model="program.totalCredit" :min="0" :max="300" :precision="1" controls-position="right" />
          <span class="hint">由方案课程自动累加</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="programDialog = false">取消</el-button>
        <el-button type="primary" @click="saveProgram(programFormRef)">保存</el-button>
      </template>
    </el-dialog>

    <!-- 方案课程抽屉 -->
    <el-drawer v-model="drawer" size="62%" :title="currentProgram ? currentProgram.name : ''">
      <div class="drawer-head">
        <span>学分合计：<b>{{ totalCredit.toFixed(1) }}</b> · 课程 {{ courseRows.length }} 门</span>
        <el-button class="btn-add" size="small" @click="addCourse">+ 添加课程</el-button>
      </div>
      <el-empty v-if="!grouped.length" description="还没有课程，点右上角添加" />
      <el-collapse v-else v-model="defaultOpen">
        <el-collapse-item v-for="g in grouped" :key="g.termNo" :name="g.termNo">
          <template #title>
            <span class="term-title">第 {{ g.termNo }} 学期 · {{ g.list.length }} 门</span>
          </template>
          <el-table :data="g.list" border size="small" @header-dragend="onHeaderDragend">
            <el-table-column prop="courseName" label="课程" min-width="160" />
            <el-table-column label="性质" width="80" align="center">
              <template #default="{ row }">{{ typeMap[row.courseType] || '必修' }}</template>
            </el-table-column>
            <el-table-column prop="credit" label="学分" width="70" align="center" />
            <el-table-column prop="hours" label="学时" width="70" align="center" />
            <el-table-column prop="teacherName" label="负责人" width="100" align="center" />
            <el-table-column label="操作" width="140" align="center">
              <template #default="{ row }">
                <el-button size="small" class="btn-edit" @click="editCourse(row)">编辑</el-button>
                <el-button size="small" type="danger" @click="delCourse(row)">移除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-collapse-item>
      </el-collapse>
    </el-drawer>

    <!-- 方案课程表单 -->
    <el-dialog v-model="courseDialog" :title="courseForm.id ? '编辑方案课程' : '添加方案课程'" width="480px">
      <el-form :model="courseForm" label-width="100px">
        <el-form-item label="课程">
          <el-select v-model="courseForm.courseId" filterable placeholder="选择课程" style="width: 100%" :disabled="!!courseForm.id">
            <el-option v-for="c in allCourses" :key="c.id" :label="`${c.name}（${c.hours}学时）`" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="修读学期">
          <el-input-number v-model="courseForm.termNo" :min="1" :max="currentProgram ? currentProgram.termCount : 8" controls-position="right" />
        </el-form-item>
        <el-form-item label="课程性质">
          <el-select v-model="courseForm.courseType" style="width: 100%">
            <el-option label="必修" :value="1" />
            <el-option label="选修" :value="2" />
            <el-option label="实践" :value="3" />
          </el-select>
        </el-form-item>
        <el-form-item label="学分">
          <el-input-number v-model="courseForm.credit" :min="0" :max="20" :precision="1" controls-position="right" />
        </el-form-item>
        <el-form-item label="学时">
          <el-input-number v-model="courseForm.hours" :min="0" :max="400" controls-position="right" />
          <span class="hint">排课时按学时自动推算：每周几节、单周/双周、上几周</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="courseDialog = false">取消</el-button>
        <el-button type="primary" @click="saveCourse">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.hint { font-size: 12px; color: #909399; margin-left: 8px; }
.drawer-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
.term-title { font-weight: 500; }
</style>
