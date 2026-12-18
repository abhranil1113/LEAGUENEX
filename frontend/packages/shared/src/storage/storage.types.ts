export type UploadState = 'IDLE' | 'INITIATING' | 'UPLOADING' | 'COMPLETING' | 'READY' | 'FAILED' | 'ABORTED';

export interface UploadProgressInfo {
  uploadId?: string;
  fileId?: string;
  filename: string;
  totalBytes: number;
  uploadedBytes: number;
  percentage: number;
  state: UploadState;
  error?: string;
}

export interface InitiateUploadRequest {
  filename: string;
  mimeType: string;
  expectedSize: number;
  ownerType: string;
  ownerId: string;
}
