import type { AxiosInstance } from 'axios';
import type { ApiResponse, GenericRecord, PageResponse } from '../../types/common';
import { unwrap } from '../http';

export function createOperationsApi(http: AxiosInstance) {
  return {
    // FileController (6)
    uploadFile: (file: File, ownerType: string, ownerId?: string, idempotencyKey?: string) => {
      const form = new FormData();
      form.append('file', file);
      form.append('ownerType', ownerType);
      if (ownerId) form.append('ownerId', ownerId);
      return unwrap(
        http.post<ApiResponse<GenericRecord>>('/api/v1/files', form, {
          headers: {
            'Content-Type': 'multipart/form-data',
            ...(idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {}),
          },
        })
      );
    },
    getFileMetadata: (fileId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/files/${fileId}`)),
    downloadFile: async (fileId: string): Promise<Blob> => {
      const res = await http.get<Blob>(`/api/v1/files/${fileId}/download`, { responseType: 'blob' });
      return res.data;
    },
    deleteFile: (fileId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/files/${fileId}`)),
    scanFile: (fileId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/files/${fileId}/scan`, {})),
    getFileScanStatus: (fileId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/files/${fileId}/scan-status`)),

    // SystemSettingsController (4)
    listSettings: () =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/settings')),
    getSetting: (key: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/settings/${key}`)),
    putSetting: (key: string, body: { value: string; description?: string }) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/settings/${key}`, body)),
    deleteSetting: (key: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/settings/${key}`)),

    // AuditOperationsController (8)
    listAuditLogs: (params?: { resourceType?: string; resourceId?: string; actorUserId?: string; organizationId?: string; action?: string; from?: string; to?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/audit/logs', { params })),
    getAuditLog: (logId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/audit/logs/${logId}`)),
    listOutboxEvents: (params?: { status?: string; aggregateType?: string; aggregateId?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/audit/outbox', { params })),
    replayOutboxEvent: (eventId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/audit/outbox/${eventId}/replay`, {})),
    listDeadLetters: (params?: { resolved?: boolean; topic?: string; consumerName?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/audit/dead-letters', { params })),
    retryDeadLetter: (eventId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/audit/dead-letters/${eventId}/retry`, {})),
    resolveDeadLetter: (eventId: string, resolutionNote: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/audit/dead-letters/${eventId}/resolve`, { resolutionNote })),
    listProcessedEvents: (params?: { consumerName?: string; eventId?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/audit/processed-events', { params })),

    // LookupController (2)
    getEnumValues: (enumType: string) =>
      unwrap(http.get<ApiResponse<{ enumType: string; values: Array<{ code: string; label: string }> }>>(`/api/v1/lookups/enums/${enumType}`)),
    getCountries: () =>
      unwrap(http.get<ApiResponse<Array<{ code: string; name: string }>>>('/api/v1/lookups/countries')),

    // SearchController (1)
    search: (params: { q: string; types?: string; organizationId?: string; page?: number; size?: number; sort?: string }) =>
      unwrap(http.get<ApiResponse<{ query: string; types: string[]; results: PageResponse<GenericRecord> }>>('/api/v1/search', { params })),
  };
}
