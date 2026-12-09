import request from '@/utils/request'

// 我的消息
export const listMessagesApi = () => request.get('/messages')

// 未读数
export const unreadCountApi = () => request.get('/messages/unread-count')

// 标记已读
export const markReadApi = (id) => request.post(`/messages/${id}/read`)

// 全部已读
export const markAllReadApi = () => request.post('/messages/read-all')
