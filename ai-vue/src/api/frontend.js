import service from '@/utils/request'

export const register = (data) => {
    return service.post('/user/add', data)
}

export const startSession = (data) => {
    return service.post('/psychological-chat/session/start', data)
}

export const getSessionList = (params) => {
    return service.get('/psychological-chat/sessions', { params })
}

export const deleteSession = (sessionId) => {
    return service.delete(`/psychological-chat/sessions/${sessionId}`)
}

export const getSessionDetail = (sessionId) => {
    return service.get(`/psychological-chat/sessions/${sessionId}/messages`)
}

export const getSessionEmotion = (sessionId) => {
    return service.get(`/psychological-chat/session/${sessionId}/emotion`)
}

export const addEmotionDiary = (data) => {
    return service.post('/emotion-diary', data)
}

// 情绪周报（LangGraph 工作流）
export const getWeeklyReport = (days = 14) => {
    return service.get('/report/weekly', { params: { days } })
}

// ---- AI 能力中心 ----
export const getAiStatus = () => service.get('/ai/status')
export const ragSearch = (q, topK = 4) => service.get('/ai/search', { params: { q, topK } })
export const analyzeEmotion = (text) => service.post('/ai/emotion', { text })
export const assessRisk = (text) => service.post('/ai/risk', { text })
export const toolEmotionTrend = (days = 7) => service.get('/ai/tools/emotion-trend', { params: { days } })
export const toolKnowledge = (q) => service.get('/ai/tools/knowledge', { params: { q } })
export const toolRisk = (text) => service.post('/ai/tools/risk', { text })

export const getKnowledgeList = (params) => {
    return service.get('/knowledge/article/page', { params })
}

export const getKnowledgeDetail = (articleId) => {
    return service.get(`/knowledge/article/${articleId}`)
}