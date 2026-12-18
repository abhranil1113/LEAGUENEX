import type { AxiosInstance } from 'axios';
import { unwrap } from '../api/http';
import type { InitiateUploadRequest, UploadProgressInfo } from './storage.types';

const ALLOWED_EXTENSIONS = ['.jpg', '.jpeg', '.png', '.webp', '.pdf'];
const MAX_SIZE_BYTES = 50 * 1024 * 1024;

export function validateUploadFile(file: File): string | null {
  const lower = file.name.toLowerCase();
  if (!ALLOWED_EXTENSIONS.some((ext) => lower.endsWith(ext))) {
    return `Unsupported file extension. Allowed: ${ALLOWED_EXTENSIONS.join(', ')}`;
  }
  if (file.size <= 0 || file.size > MAX_SIZE_BYTES) {
    return `File size must be between 1 byte and 50 MB`;
  }
  return null;
}

async function putWithRetry(url: string, body: Blob, signal: AbortSignal, retries = 3): Promise<string | null> {
  let attempt = 0;
  while (true) {
    try {
      // Direct browser-to-object-storage PUT: never attach LEAGUENEX JWT
      const resp = await fetch(url, { method: 'PUT', body, signal });
      if (!resp.ok) throw new Error(`Storage PUT failed (${resp.status})`);
      return resp.headers.get('ETag');
    } catch (err) {
      if (signal.aborted) throw err;
      attempt++;
      if (attempt >= retries) throw err;
      await new Promise((r) => setTimeout(r, 300 * Math.pow(2, attempt)));
    }
  }
}

export async function uploadFilePresigned(
  http: AxiosInstance,
  file: File,
  meta: Omit<InitiateUploadRequest, 'filename' | 'mimeType' | 'expectedSize'>,
  onProgress: (info: UploadProgressInfo) => void,
  signal: AbortSignal
): Promise<{ uploadId: string; fileId: string }> {
  const validationError = validateUploadFile(file);
  if (validationError) {
    throw new Error(validationError);
  }

  onProgress({
    filename: file.name,
    totalBytes: file.size,
    uploadedBytes: 0,
    percentage: 0,
    state: 'INITIATING',
  });

  const init = await unwrap<Record<string, any>>(
    http.post('/api/v1/files/uploads/initiate', {
      filename: file.name,
      mimeType: file.type || 'application/octet-stream',
      expectedSize: file.size,
      ownerType: meta.ownerType,
      ownerId: meta.ownerId,
    })
  );

  const uploadId = String(init.uploadId);
  const method = String(init.uploadMethod);
  const partSize = Number(init.partSizeBytes || 5 * 1024 * 1024);

  try {
    let etag: string | null = null;
    if (method === 'SINGLE_PUT') {
      onProgress({ uploadId, filename: file.name, totalBytes: file.size, uploadedBytes: 0, percentage: 10, state: 'UPLOADING' });
      etag = await putWithRetry(String(init.presignedUrl), file, signal);
      onProgress({ uploadId, filename: file.name, totalBytes: file.size, uploadedBytes: file.size, percentage: 90, state: 'COMPLETING' });
    } else {
      const totalParts = Math.ceil(file.size / partSize);
      let completedBytes = 0;
      for (let partNumber = 1; partNumber <= totalParts; partNumber++) {
        if (signal.aborted) throw new Error('Upload aborted');
        const start = (partNumber - 1) * partSize;
        const end = Math.min(start + partSize, file.size);
        const chunk = file.slice(start, end);
        const partRes = await unwrap<Record<string, any>>(
          http.get(`/api/v1/files/uploads/${uploadId}/parts/${partNumber}/url`)
        );
        etag = await putWithRetry(String(partRes.presignedUrl), chunk, signal);
        completedBytes += chunk.size;
        onProgress({
          uploadId,
          filename: file.name,
          totalBytes: file.size,
          uploadedBytes: completedBytes,
          percentage: Math.round((completedBytes / file.size) * 90),
          state: 'UPLOADING',
        });
      }
      onProgress({ uploadId, filename: file.name, totalBytes: file.size, uploadedBytes: file.size, percentage: 95, state: 'COMPLETING' });
    }

    const done = await unwrap<Record<string, any>>(
      http.post(`/api/v1/files/uploads/${uploadId}/complete`, { actualSize: file.size, providerEtag: etag })
    );
    const fileId = String(done.fileId);
    onProgress({ uploadId, fileId, filename: file.name, totalBytes: file.size, uploadedBytes: file.size, percentage: 100, state: 'READY' });
    return { uploadId, fileId };
  } catch (err: any) {
    if (signal.aborted) {
      await http.post(`/api/v1/files/uploads/${uploadId}/abort`, {}).catch(() => {});
      onProgress({ uploadId, filename: file.name, totalBytes: file.size, uploadedBytes: 0, percentage: 0, state: 'ABORTED' });
    } else {
      onProgress({ uploadId, filename: file.name, totalBytes: file.size, uploadedBytes: 0, percentage: 0, state: 'FAILED', error: err?.message || 'Upload failed' });
    }
    throw err;
  }
}
