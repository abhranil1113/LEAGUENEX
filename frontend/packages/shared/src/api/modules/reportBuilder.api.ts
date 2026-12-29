import type { AxiosInstance } from 'axios';
import { unwrap } from '../http';

export function createReportBuilderApi(http: AxiosInstance) {
  return {
    listDatasets: () =>
      unwrap<Array<Record<string, unknown>>>(http.get('/api/v1/analytics/datasets')),
    createReport: (body: {
      name: string;
      description?: string;
      datasetId: string;
      dimensions?: string[];
      metrics?: string[];
      chartType?: string;
      visibility?: string;
    }) => unwrap<Record<string, unknown>>(http.post('/api/v1/analytics/reports', body)),
    listReports: () =>
      unwrap<Array<Record<string, unknown>>>(http.get('/api/v1/analytics/reports')),
    updateReport: (reportId: string, body: Record<string, unknown>) =>
      unwrap<Record<string, unknown>>(http.put(`/api/v1/analytics/reports/${reportId}`, body)),
    duplicateReport: (reportId: string) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/analytics/reports/${reportId}/duplicate`)),
    deleteReport: (reportId: string) =>
      unwrap<void>(http.delete(`/api/v1/analytics/reports/${reportId}`)),
    executeReport: (reportId: string, limit = 100) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/analytics/reports/${reportId}/execute?limit=${limit}`)),
    previewDataset: (datasetId: string, limit = 50) =>
      unwrap<Array<Record<string, unknown>>>(http.post(`/api/v1/analytics/reports/preview?datasetId=${encodeURIComponent(datasetId)}&limit=${limit}`)),
    createSchedule: (reportId: string, body: { frequency: string; exportFormat?: string; timezone?: string; recipients?: string[] }) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/analytics/reports/${reportId}/schedules`, body)),
    listSchedules: () =>
      unwrap<Array<Record<string, unknown>>>(http.get('/api/v1/analytics/schedules')),
    compareLeagues: (leagueIds: string[]) =>
      unwrap<Record<string, unknown>>(http.post('/api/v1/analytics/comparisons/leagues', leagueIds)),
    compareClubs: (clubIds: string[]) =>
      unwrap<Record<string, unknown>>(http.post('/api/v1/analytics/comparisons/clubs', clubIds)),
    forecastAttendance: (venueId: string) =>
      unwrap<Record<string, unknown>>(http.get(`/api/v1/analytics/attendance/forecast?venueId=${encodeURIComponent(venueId)}`)),
    detectAnomalies: (leagueId: string) =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/analytics/anomalies?leagueId=${encodeURIComponent(leagueId)}`)),
  };
}
