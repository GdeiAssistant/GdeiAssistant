import request from '../utils/request'

export const postModerationReport = (data, config = {}) => request.post('/moderation/report', data, config)
