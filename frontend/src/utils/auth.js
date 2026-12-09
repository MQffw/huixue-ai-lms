/**
 * 登录用户信息统一读取入口
 * localStorage 数据被手动改坏时返回 null，避免各页面裸 JSON.parse 白屏
 */
export function getLoginUser() {
  try {
    const raw = localStorage.getItem('loginUser')
    const user = raw ? JSON.parse(raw) : null
    if (user && user.role) return user
    return null
  } catch (e) {
    return null
  }
}

export function getLoginRole() {
  const user = getLoginUser()
  return user ? user.role : ''
}
