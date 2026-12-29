import type { AxiosInstance } from 'axios';
import type { PageResponse } from '../../types/common';
import { unwrap } from '../http';

export function createSupportMonitoringApi(http: AxiosInstance) {
  return {
    submitTicket: (formData: FormData) =>
      unwrap<Record<string, unknown>>(
        http.post('/api/v1/support/tickets', formData, { headers: { 'Content-Type': 'multipart/form-data' } })
      ),
    myTickets: (params?: { page?: number; size?: number }) => {
      const qs = new URLSearchParams();
      if (params?.page !== undefined) qs.set('page', String(params.page));
      if (params?.size !== undefined) qs.set('size', String(params.size));
      const q = qs.toString();
      return unwrap<PageResponse<Record<string, unknown>>>(http.get(`/api/v1/support/tickets/me${q ? `?${q}` : ''}`));
    },
    getTicketDetail: (ticketId: string) =>
      unwrap<Record<string, unknown>>(http.get(`/api/v1/support/tickets/${ticketId}`)),
    replyToTicket: (ticketId: string, message: string) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/support/tickets/${ticketId}/reply`, { message })),
    adminListTickets: (params?: { portal?: string; status?: string; priority?: string; search?: string; page?: number; size?: number }) => {
      const qs = new URLSearchParams();
      if (params?.portal) qs.set('portal', params.portal);
      if (params?.status) qs.set('status', params.status);
      if (params?.priority) qs.set('priority', params.priority);
      if (params?.search) qs.set('search', params.search);
      if (params?.page !== undefined) qs.set('page', String(params.page));
      if (params?.size !== undefined) qs.set('size', String(params.size));
      const q = qs.toString();
      return unwrap<PageResponse<Record<string, unknown>>>(http.get(`/api/v1/admin/support/tickets${q ? `?${q}` : ''}`));
    },
    adminUpdateStatus: (ticketId: string, status: string, note?: string) =>
      unwrap<Record<string, unknown>>(http.patch(`/api/v1/admin/support/tickets/${ticketId}/status`, { status, note })),
    adminInternalNote: (ticketId: string, message: string) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/admin/support/tickets/${ticketId}/internal-notes`, { message })),
    adminHealth: () => unwrap<Record<string, unknown>>(http.get('/api/v1/admin/monitoring/health')),
  };
}
