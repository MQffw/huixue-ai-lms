import request from '@/utils/request'

// 图形验证码：{ captchaId, img(base64) }
export const captchaApi = () => request.get('/auth/captcha')

// 登录：{ username, password, captchaId, captchaCode }
export const loginApi = (data) => request.post('/auth/login', data)

// 刷新令牌：用 refreshToken 换新的一对 token
export const refreshApi = (refreshToken) => request.post('/auth/refresh', { refreshToken })

// 退出登录：撤销 refreshToken
export const logoutApi = (refreshToken) => request.post('/auth/logout', { refreshToken })

// 修改密码（教师/学生通用，按登录身份落到 emp / student 表）
export const updatePasswordApi = (data) => request.put('/auth/password', data)

// 强制修改密码（被重置后首次登录使用，免旧密码）
export const forceChangePasswordApi = (newPassword) => request.put('/auth/password/force', { newPassword })

// 管理员重置密码：type = teacher | student
export const resetPasswordApi = (type, id) => request.put('/auth/reset-password', { type, id })
