// 图片等静态资源的前缀
// 本地开发默认留空：后端返回相对路径时直接拼接（需要后端提供 /file/upload 之类的接口）
// 连远程演示环境时由 .env.remote 里的 VITE_FILE_BASE_URL 提供
export const fileBaseUrl = import.meta.env.VITE_FILE_BASE_URL || ''
