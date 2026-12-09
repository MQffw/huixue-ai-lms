import request from '@/utils/request'

//分页条件查询
export const queryPageApi = (clazzId, name, page, pageSize) =>
  request.get(`/students?clazzId=${clazzId ?? ''}&name=${encodeURIComponent(name || '')}&page=${page}&pageSize=${pageSize}`)

//新增学生
export const addApi = (stu) => request.post('/students', stu)

//根据ID查询学生
export const queryInfoApi = (id) => request.get(`/students/${id}`)

//修改学生
export const updateApi = (stu) => request.put(`/students`, stu)

//删除学生
export const deleteApi = (ids) => request.delete(`/students/${ids}`)

//查询全部学生
export const queryAllApi = () => request.get('/students/list')
