// Barrel re-export — all existing imports from '@/services/api.ts' remain valid.
export { default } from './http';
export { sendApi } from './sendApi';
export { adminApi } from './adminApi';
export { configApi } from './configApi';
export { settingsApi } from './settingsApi';
export { authApi } from './authApi';
export type { SendCreateRequest, SendResponse, SendPublicResponse, FileMetadata, SendHistoryEntry, SendHistoryPage, SendHistoryStatus } from './sendApi';
export type { StorageMetrics, CleanupResult, PagedResponse, AdminStats, DeletedSend } from './adminApi';
export type { ThemeConfig, SendPolicy } from './configApi';
export type { AuthTokenResponse } from './authApi';
