import React, { useRef, useState } from 'react';
import { useAuth } from '../auth/AuthContext';
import { uploadFilePresigned } from '../storage/uploadManager';
import type { UploadProgressInfo } from '../storage/storage.types';

export function FileUpload({
  ownerType,
  ownerId,
  onUploaded,
}: {
  ownerType: string;
  ownerId: string;
  onUploaded?: (res: { uploadId: string; fileId: string }) => void;
}) {
  const { http } = useAuth() as any;
  const [progress, setProgress] = useState<UploadProgressInfo | null>(null);
  const abortRef = useRef<AbortController | null>(null);

  const handleFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file || !http) return;
    abortRef.current = new AbortController();
    try {
      const res = await uploadFilePresigned(http, file, { ownerType, ownerId }, setProgress, abortRef.current.signal);
      onUploaded?.(res);
    } catch {
      // handled in progress state
    }
  };

  return (
    <div style={{ display: 'grid', gap: 8 }}>
      <input type="file" onChange={handleFile} />
      {progress && (
        <div style={{ fontSize: 12, padding: 8, background: '#f9fafb', borderRadius: 6, border: '1px solid #e5e7eb' }}>
          <div><strong>{progress.filename}</strong> — {progress.state} ({progress.percentage}%)</div>
          {progress.error && <div style={{ color: '#dc2626' }}>{progress.error}</div>}
          {progress.state === 'UPLOADING' && (
            <button type="button" onClick={() => abortRef.current?.abort()} style={{ marginTop: 4, fontSize: 11 }}>Cancel</button>
          )}
        </div>
      )}
    </div>
  );
}
