import type { AxiosInstance } from 'axios';
import type { ApiResponse, GenericRecord, PageResponse } from '../../types/common';
import { unwrap } from '../http';

export function createRegistrationContractTransferApi(http: AxiosInstance) {
  return {
    // RegistrationController (10)
    listRegistrations: (params?: { status?: string; seasonId?: string; teamId?: string; athleteId?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/registrations', { params })),
    createRegistration: (body: { athleteId: string; seasonId: string; teamId: string; jerseyNumber?: number; notes?: string }, idempotencyKey?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/registrations', body, idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined)),
    getRegistration: (registrationId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/registrations/${registrationId}`)),
    updateRegistrationJerseyNumber: (registrationId: string, jerseyNumber: number) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/registrations/${registrationId}/jersey-number`, { jerseyNumber })),
    approveRegistration: (registrationId: string, note?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/registrations/${registrationId}/approve`, note ? { note } : {})),
    rejectRegistration: (registrationId: string, reason: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/registrations/${registrationId}/reject`, { reason })),
    requestRegistrationChanges: (registrationId: string, reason: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/registrations/${registrationId}/request-changes`, { reason })),
    withdrawRegistration: (registrationId: string, reason?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/registrations/${registrationId}/withdraw`, reason ? { reason } : {})),
    getRegistrationHistory: (registrationId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/registrations/${registrationId}/history`)),
    bulkApproveRegistrations: (registrationIds: string[]) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/registrations/bulk-approve', { registrationIds })),

    // ContractController (8)
    listContracts: (params?: { athleteId?: string; teamId?: string; status?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/contracts', { params })),
    createContract: (body: { athleteId: string; teamId: string; contractNumber: string; startDate: string; endDate?: string; salaryAmount?: number; currency?: string }, idempotencyKey?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/contracts', body, idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined)),
    getContract: (contractId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/contracts/${contractId}`)),
    updateContract: (contractId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/contracts/${contractId}`, body)),
    activateContract: (contractId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/contracts/${contractId}/activate`)),
    terminateContract: (contractId: string, reason?: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/contracts/${contractId}/terminate`, reason ? { reason } : {})),
    uploadContractDocument: (contractId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/contracts/${contractId}/document`, body)),
    getContractDocument: (contractId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/contracts/${contractId}/document`)),

    // TransferController (10)
    listTransfers: (params?: { status?: string; transferType?: string; athleteId?: string; fromTeamId?: string; toTeamId?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/transfers', { params })),
    createTransfer: (body: { athleteId: string; fromTeamId?: string; toTeamId: string; seasonId?: string; transferWindowId?: string; transferType: string; transferFee?: number; proposedStartDate?: string; proposedEndDate?: string; notes?: string }, idempotencyKey?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/transfers', body, idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined)),
    getTransfer: (transferId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/transfers/${transferId}`)),
    submitTransfer: (transferId: string, idempotencyKey?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/transfers/${transferId}/submit`, {}, idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined)),
    approveTransfer: (transferId: string, idempotencyKey?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/transfers/${transferId}/approve`, {}, idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined)),
    rejectTransfer: (transferId: string, reason: string, idempotencyKey?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/transfers/${transferId}/reject`, { reason }, idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined)),
    completeTransfer: (transferId: string, idempotencyKey?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/transfers/${transferId}/complete`, {}, idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined)),
    cancelTransfer: (transferId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/transfers/${transferId}/cancel`, {})),
    getTransferHistory: (transferId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/transfers/${transferId}/history`)),
    getTransferApprovals: (transferId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/transfers/${transferId}/approvals`)),
  };
}
