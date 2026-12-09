<script setup>
import { onHeaderDragend } from '@/utils/elTable'
import { ref, onMounted, nextTick } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { queryPageApi, addEmpApi, queryInfoApi, updateEmpApi, deleteEmpApi} from '@/api/emp'
import { resetPasswordApi } from '@/api/login'

//职位列表数据
const jobs = ref([{ name: '班主任', value: 1 },{ name: '讲师', value: 2 },{ name: '学工主管', value: 3 },{ name: '教研主管', value: 4 },{ name: '咨询师', value: 5 },{ name: '其他', value: 6 }])
//性别列表数据
const genders = ref([{ name: '男', value: 1 }, { name: '女', value: 2 }])

const searchEmp = ref({
  name: '',
  gender: ''
})

onMounted(() => {
  handleSearch()
})

//查询员工
const handleSearch = async () => {
  try {
    const result = await queryPageApi(searchEmp.value.name, searchEmp.value.gender, currentPage.value, pageSize.value);
    if (result.code === 1) {
      empList.value = result.data.rows
      total.value = result.data.total
    }
  } catch (e) {
    // 错误提示由 request 拦截器统一处理，这里避免未捕获异常打断后续逻辑
  }
}

const handleReset = () => {
  // 清空表单
  searchEmp.value = {
    name: '',
    gender: ''
  }
  handleSearch()
}

// 示例数据
const empList = ref([])

// 分页配置
const currentPage = ref(1)
const pageSize = ref(10)
const total = ref(0)

// 职位转换函数
const getJobTitle = (job) => {
  switch (job) {
    case 1:
      return '班主任'
    case 2:
      return '讲师'
    case 3:
      return '学工主管'
    case 4:
      return '教研主管'
    case 5:
      return '咨询师'
    default:
      return '其他'
  }
}

// 分页处理
const handleSizeChange = (val) => {
  pageSize.value = val
  handleSearch()
}
const handleCurrentChange = (val) => {
  currentPage.value = val
  handleSearch()
}

// 操作处理
const handleEdit = async (id) => {
  try {
    const result = await queryInfoApi(id)
    if (result.code !== 1 || !result.data) {
      ElMessage.error(result.msg || '查询员工详情失败')
      return
    }
    dialogTitle.value = '修改员工'
    // 后端返回的是完整手机号，直接回显，改或不改都能正常提交
    employee.value = { ...result.data }

    dialogVisible.value = true
    // 弹窗内容首次打开才渲染，等一个 tick 再清校验，避免 ref 为 null
    await nextTick()
    employeeFormRef.value?.clearValidate()
  } catch (e) {
    // 错误提示由 request 拦截器统一处理
  }
}

// 删除单个员工
const handleDelete = async (id) => {
  //弹出一个确认框, 如果确认, 就删除;
  ElMessageBox.confirm('确定删除该员工吗?', '提示', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning'
  }).then(async () => {
    // 删除员工
    const result = await deleteEmpApi(id);
    if(result.code){
      ElMessage.success('删除员工成功')
      handleSearch()
    }else{
      ElMessage.error(result.msg)
    }
  })
}

// 时间显示：列表列宽有限，只到日期
import { fmtDate } from '@/utils/format'

// 重置密码为默认密码（管理员）
const handleResetPassword = (row) => {
  ElMessageBox.confirm(
    `确定将「${row.name}（${row.empNo}）」的密码重置为默认密码 123456 吗？重置后该账号登录时必须先修改密码。`,
    '重置密码',
    { confirmButtonText: '确定重置', cancelButtonText: '取消', type: 'warning' }
  ).then(async () => {
    const result = await resetPasswordApi('teacher', row.id)
    if (result.code === 1) {
      ElMessage.success('已重置为 123456，该账号下次登录需修改密码')
    } else {
      ElMessage.error(result.msg || '重置失败')
    }
  }).catch(() => {})
}

//新增员工
const addEmp = async () => {
  dialogTitle.value = '新增员工'
  // 这里一定要用全新的空白对象，不能调 resetFields：
  // el-form 的 resetFields 是重置为"表单首次挂载时的快照"，
  // 如果先编辑过某个员工，表单快照里就是那个员工的数据，新增时会被原样写回来，
  // 表单看起来"没清空"，用户以为填好了其实提交的是上一个员工的信息。
  employee.value = {
    empNo: '',
    name: '',
    gender: '',
    phone: '',
    job: ''
  }
  dialogVisible.value = true
  await nextTick()
  employeeFormRef.value?.clearValidate()
}


//新增/修改表单
const employeeFormRef = ref(null)
const employee = ref({
  empNo: '',
  name: '',
  gender: '',
  phone: '',
  job: ''
})

// 手机号校验：后端返回的是完整号码，编辑时原样回显，按 11 位规则校验即可
const validatePhone = (rule, value, callback) => {
  const phone = (value || '').trim()
  if (!phone) {
    return callback(new Error('请输入手机号'))
  }
  if (!/^1[3-9]\d{9}$/.test(phone)) {
    return callback(new Error('请输入有效的11位手机号'))
  }
  callback()
}

//表单校验规则
// 验证规则
const rules = ref({
  empNo: [
    { required: true, message: '请输入工号', trigger: 'blur' },
    { pattern: /^\d{4}[23]\d{5}$/, message: '格式：年份+身份码(2教师/3管理员)+5位序号，如 2026200001', trigger: 'blur' }
  ],
  name: [
    { required: true, message: '请输入姓名', trigger: 'blur' },
    { min: 2, max: 50, message: '姓名长度应在2到50个字符之间', trigger: 'blur' }
  ],
  gender: [
    { required: true, message: '请选择性别', trigger: 'change' }
  ],
  phone: [
    { validator: validatePhone, trigger: ['blur', 'change'] }
  ]
});

// 控制弹窗
const dialogVisible = ref(false)
const dialogTitle = ref('新增员工')
const saving = ref(false) // 保存中，防止连点重复提交

//保存员工信息
const save = async () => {
  if (!employeeFormRef.value || saving.value) return

  // 校验不通过时一定要给反馈，否则表现就是"点了保存完全没反应"
  try {
    await employeeFormRef.value.validate()
  } catch {
    ElMessage.warning('请先补全或修正表单中标红的必填项')
    return
  }

  const isEdit = !!employee.value.id

  // 组装提交数据
  const payload = { ...employee.value }

  if (payload.phone) payload.phone = payload.phone.trim()
  // 空串统一转 null，避免后端做数字转换时报参数错误
  ;['job'].forEach(key => {
    if (payload[key] === '') payload[key] = null
  })
  if (payload.empNo) payload.empNo = payload.empNo.trim()
  if (payload.name) payload.name = payload.name.trim()

  try {
    saving.value = true
    const result = isEdit ? await updateEmpApi(payload) : await addEmpApi(payload)
    if (result.code === 1) {
      ElMessage.success(isEdit ? '修改员工成功' : '新增员工成功')
      dialogVisible.value = false
      if (!isEdit) currentPage.value = 1 // 新增的记录按创建时间倒序，回第一页才看得到
      handleSearch()
    } else {
      ElMessage.error(result.msg || '操作失败')
    }
  } catch (e) {
    // 400/500 的业务提示已由 request 拦截器统一弹出，这里兜住异常避免 unhandled rejection
  } finally {
    saving.value = false
  }
}

// 存储选中的 ID
const selectedIds = ref([]);

// 处理复选框选择变化的函数
function handleSelectionChange(selection) {
  const ids = selection.map(item => item.id);
  selectedIds.value = ids;
}

//批量删除
const deleteByIds = async () => {
  //弹出一个确认框, 如果确认, 就删除;
  ElMessageBox.confirm('确定删除选中员工吗?', '提示', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning'
  }).then(async () => {
    // 删除员工
    const result = await deleteEmpApi(selectedIds.value);
    if(result.code){
      ElMessage.success('删除员工成功')
      handleSearch()
    }else{
      ElMessage.error(result.msg)
    }
  })
}

</script>

<template>
  <div class="page-container">
    <div class="page-header-bar">
      <div class="page-title-group">
        <h2><span class="title-accent"></span>员工管理</h2>
      </div>
      <div>
        <el-button class="btn-add" @click="addEmp"> + 新增员工</el-button>
        <el-button type="danger" @click="deleteByIds"> - 批量删除</el-button>
      </div>
    </div>

    <div class="filter-card">
      <el-form :inline="true" :model="searchEmp">
        <el-form-item label="姓名">
          <el-input v-model="searchEmp.name" placeholder="请输入员工姓名"></el-input>
        </el-form-item>

        <el-form-item label="性别">
          <el-select v-model="searchEmp.gender" placeholder="请选择">
            <el-option label="男" value="1"></el-option>
            <el-option label="女" value="2"></el-option>
          </el-select>
        </el-form-item>

        <el-form-item>
          <el-button type="primary" @click="handleSearch">查询</el-button>
          <el-button type="danger" @click="handleReset">清空</el-button>
        </el-form-item>
      </el-form>
    </div>

    <!-- 表格 -->
    <div class="table-card">
      <el-table :data="empList" border style="width: 100%" fit @selection-change="handleSelectionChange" @header-dragend="onHeaderDragend">
        <el-table-column type="selection" width="55" align="center"></el-table-column>
        <el-table-column prop="empNo" label="工号" width="120" align="center"></el-table-column>
        <el-table-column prop="name" label="姓名" width="100" align="center"></el-table-column>
        <el-table-column label="性别" width="60" align="center">
          <template #default="scope">{{ scope.row.gender == 1 ? '男' : '女' }}</template>
        </el-table-column>
        <el-table-column label="职位" min-width="140" align="center">
          <template #default="scope">{{ getJobTitle(scope.row.job) }}</template>
        </el-table-column>
        <el-table-column label="最后更新" align="center" width="118">
          <template #default="scope">{{ fmtDate(scope.row.updateTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" align="center" width="300">
          <template #default="scope">
            <el-button size="small" class="btn-edit" @click="handleEdit(scope.row.id)">编辑</el-button>
            <el-button size="small" class="btn-reset" @click="handleResetPassword(scope.row)">重置密码</el-button>
            <el-button size="small" type="danger" @click="handleDelete(scope.row.id)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <!-- 分页 -->
    <el-pagination
      @size-change="handleSizeChange"
      @current-change="handleCurrentChange"
      :current-page="currentPage"
      :page-sizes="[10, 20, 30, 40]"
      :page-size="pageSize"
      layout="total, sizes, prev, pager, next, jumper"
      :total="total"
    >
    </el-pagination>

    <!-- 新增/修改员工的对话框 -->
    <el-dialog v-model="dialogVisible" :title="dialogTitle">
      <el-form ref="employeeFormRef" :model="employee" :rules="rules" label-width="80px">
        <!-- 基本信息 -->
        <!-- 第一行 -->
        <el-row :gutter="20">
          <el-col :span="12">
            <el-form-item label="工号" prop="empNo">
              <el-input v-model="employee.empNo" placeholder="年份+2+5位序号，如 2026200001"></el-input>
            </el-form-item>
          </el-col>

          <el-col :span="12">
            <el-form-item label="姓名" prop="name">
              <el-input v-model="employee.name" placeholder="请输入员工姓名"></el-input>
            </el-form-item>
          </el-col>
        </el-row>

        <!-- 第二行 -->
        <el-row :gutter="20">
          <el-col :span="12">
            <el-form-item label="性别" prop="gender">
              <el-select v-model="employee.gender" placeholder="请选择性别" style="width: 100%;">
                <el-option v-for="gender in genders" :key="gender.name" :label="gender.name" :value="gender.value"></el-option>
              </el-select>
            </el-form-item>
          </el-col>

          <el-col :span="12">
            <el-form-item label="手机号" prop="phone">
              <el-input v-model="employee.phone" placeholder="请输入员工手机号"></el-input>
            </el-form-item>
          </el-col>
        </el-row>

        <!-- 第三行 -->
        <el-row :gutter="20">
          <el-col :span="12">
            <el-form-item label="职位">
              <el-select v-model="employee.job" placeholder="请选择职位" style="width: 100%;">
                <el-option v-for="job in jobs" :key="job.name" :label="job.name" :value="job.value"></el-option>
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>


      </el-form>

      <!-- 底部按钮 -->
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="dialogVisible = false">取消</el-button>
          <el-button type="primary" @click="save">保存</el-button>
        </span>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.avatar {
  width: 36px;
  height: 36px;
  border-radius: 6px;
  object-fit: cover;
}
.avatar-uploader .avatar {
  width: 78px;
  height: 78px;
  display: block;
  border-radius: 6px;
}
.avatar-uploader .el-upload {
  border: 1px dashed rgba(0, 0, 0, 0.15);
  border-radius: 6px;
  cursor: pointer;
  position: relative;
  overflow: hidden;
  transition: all 0.3s ease;
}

.avatar-uploader .el-upload:hover {
  border-color: #E60012;
}

.el-icon.avatar-uploader-icon {
  font-size: 28px;
  color: rgba(0, 0, 0, 0.3);
  width: 78px;
  height: 78px;
  text-align: center;
  border: 1px dashed rgba(0, 0, 0, 0.15);
}
</style>