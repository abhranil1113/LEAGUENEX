import type { AxiosInstance } from 'axios';
import { unwrap } from '../http';

export function createClubOperationsApi(http: AxiosInstance) {
  return {
    createStaff: (clubId: string, body: { fullName: string; department?: string; designation: string; contactPhone?: string; contactEmail?: string }) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/clubs/${clubId}/operations/staff`, body)),
    listStaff: (clubId: string) =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/clubs/${clubId}/operations/staff`)),
    submitDocument: (clubId: string, body: { category?: string; documentTitle: string; fileUploadId?: string }) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/clubs/${clubId}/operations/compliance-documents`, body)),
    listDocuments: (clubId: string) =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/clubs/${clubId}/operations/compliance-documents`)),
    reviewDocument: (clubId: string, documentId: string, body: { status: 'UNDER_REVIEW' | 'VERIFIED' | 'REJECTED' | 'REQUIRES_RENEWAL'; remarks?: string }) =>
      unwrap<Record<string, unknown>>(
        http.patch(`/api/v1/clubs/${clubId}/operations/compliance-documents/${documentId}/review`, body)
      ),
    getFinancialSummary: (clubId: string) =>
      unwrap<Record<string, unknown>>(http.get(`/api/v1/clubs/${clubId}/operations/financial-summary`)),
  };
}
