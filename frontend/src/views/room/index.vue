<script setup>
import { onHeaderDragend } from '@/utils/elTable'
import { onMounted, ref } from 'vue'
import { queryListApi, addApi, updateApi, deleteApi } from '@/api/room'
import { ElMessage, ElMessageBox } from 'element-plus'

const typeOptions = [
  { label: '普通教室', value: 1 },
  { label: '机房', value: 2 },
  { label: '实验室', value: 3 },
  { label: '阶梯教室', value: 4 }
]
const typeMap = { 1: '普通', 2: '机房', 3: '实验室', 4: '阶梯' }

const searchForm = ref({ keyword: '', roomType: null })
const tableData = ref([])
const loading = ref(false)

const dialog = ref(false)
const formRef = ref()
const form = ref({ id: null, code: '', building: '', capacity: 60, roomType: 1, status: 1, remark: '' })
const rules = {
  code: [{ required: true, message: '教室编号必填，如 J10-101', trigger: 'blur' }]
}

const queryPage = async () => {
  loading.value = true
  try {
    const r = await queryListApi({
      keyword: searchForm.value.keyword || undefined,
      roomType: searchForm.value.roomType || undefined
    })
    if (r.code) tableData.value = r.data
  } finally {
    loading.value = false
  }
}
const clear = () => {
  searchForm.value = { keyword: '', roomType: null }
  queryPage()
}

const addRoom = () => {
  form.value = { id: null, code: '', building: 'J10', capacity: 60, roomType: 1, status: 1, remark: '' }
  dialog.value = true
}
const editRoom = (row) => {
  form.value = { ...row }
  dialog.value = true
}
const saveRoom = async (ref0) => {
  await ref0.validate(async (ok) => {
    if (!ok) return
    const r = form.value.id ? await updateApi(form.value) : await addApi(form.value)
    if (r.code) {
      ElMessage.success('保存成功')
      dialog.value = false
      queryPage()
    } else {
      ElMessage.error(r.msg || '保存失败')
    }
  })
}
const delRoom = (row) => {
  ElMessageBox.confirm(`确定删除教室「${row.code}」吗？已被排课引用的教室无法删除。`, '删除教室', { type: 'warning' })
    .then(async () => {
      const r = await deleteApi(row.id)
      if (r.code) {
        ElMessage.success('已删除')
        queryPage()
      } else {
        ElMessage.error(r.msg || '删除失败')
      }
    }).catch(() => {})
}

onMounted(queryPage)
</script>

<template>
  <div class="page-container">
    <div class="page-header-bar">
      <div class="page-title-group" style="flex-direction: column; align-items: flex-start; gap: 2px">
        <h2><span class="title-accent"></span>教室管理</h2>
        <div class="page-subtitle">排课的资源单位：编号、楼栋、容量、类型；排课时从可用教室中分配</div>
      </div>
      <div class="head-actions">
        <el-button class="btn-add" @click="addRoom">+ 新增教室</el-button>
      </div>
    </div>

    <div class="filter-card">
      <el-form :inline="true" :model="searchForm">
        <el-form-item label="关键字">
          <el-input v-model="searchForm.keyword" placeholder="编号或楼栋，如 J10" clearable style="width: 200px" />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="searchForm.roomType" placeholder="全部" clearable style="width: 140px">
            <el-option v-for="t in typeOptions" :key="t.value" :label="t.label" :value="t.value" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="queryPage">查询</el-button>
          <el-button type="danger" @click="clear">清空</el-button>
        </el-form-item>
      </el-form>
    </div>

    <div class="table-card">
      <el-table :data="tableData" border stripe v-loading="loading" @header-dragend="onHeaderDragend">
        <el-table-column prop="code" label="教室编号" min-width="140" />
        <el-table-column prop="building" label="楼栋" width="100" align="center" />
        <el-table-column prop="capacity" label="容量" width="90" align="center" />
        <el-table-column label="类型" width="110" align="center">
          <template #default="{ row }">
            <el-tag size="small" effect="plain">{{ typeMap[row.roomType] || '普通' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.status === 1" size="small" type="success" effect="plain">可用</el-tag>
            <el-tag v-else size="small" type="info" effect="plain">停用</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
        <el-table-column label="操作" width="150" align="center" fixed="right">
          <template #default="{ row }">
            <el-button size="small" class="btn-edit" @click="editRoom(row)">编辑</el-button>
            <el-button size="small" type="danger" @click="delRoom(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialog" :title="form.id ? '编辑教室' : '新增教室'" width="480px">
      <el-form :model="form" :rules="rules" ref="formRef" label-width="90px">
        <el-form-item label="教室编号" prop="code">
          <el-input v-model="form.code" placeholder="如 J10-101" />
        </el-form-item>
        <el-form-item label="楼栋">
          <el-input v-model="form.building" placeholder="如 J10" />
        </el-form-item>
        <el-form-item label="容量">
          <el-input-number v-model="form.capacity" :min="1" :max="500" controls-position="right" />
          <span class="hint">座位数，排课时用于容量校验</span>
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="form.roomType" style="width: 100%">
            <el-option v-for="t in typeOptions" :key="t.value" :label="t.label" :value="t.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio :label="1">可用</el-radio>
            <el-radio :label="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" placeholder="可空" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" @click="saveRoom(formRef)">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.hint { font-size: 12px; color: var(--text-tertiary); margin-left: 8px; }
</style>
