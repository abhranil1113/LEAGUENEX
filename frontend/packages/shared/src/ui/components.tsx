import React from 'react';
import { ChevronLeft, ChevronRight, X } from 'lucide-react';

export type PastelTone =
  | 'emerald'
  | 'blue'
  | 'amber'
  | 'cyan'
  | 'orange'
  | 'rose'
  | 'violet'
  | 'slate';

export function StatCard({
  label,
  value,
  icon,
  tone = 'slate',
  hint,
}: {
  label: string;
  value: string | number;
  icon: React.ReactNode;
  tone?: PastelTone;
  hint?: string;
}) {
  return (
    <div className={`lx-kpi-card lx-kpi-${tone}`} title={hint}>
      <div className="lx-kpi-top">
        <div className="lx-kpi-icon">{icon}</div>
        <div className="lx-kpi-value">{value}</div>
      </div>
      <div className="lx-kpi-label">{label}</div>
    </div>
  );
}

export function StatusBadge({ status }: { status?: string | null }) {
  const s = (status || 'UNKNOWN').toUpperCase();
  let cls = 'lx-badge-gray';
  if (['ACTIVE', 'APPROVED', 'COMPLETED', 'CLEAN', 'PUBLISHED', 'VERIFIED', 'UPHELD'].includes(s)) {
    cls = 'lx-badge-green';
  } else if (['PENDING', 'UNDER_REVIEW', 'IN_PROGRESS', 'SCHEDULED', 'PLANNED', 'DRAFT', 'REGISTRATION_OPEN', 'PROCESSING'].includes(s)) {
    cls = 'lx-badge-amber';
  } else if (['CONFIRMED', 'REQUESTED', 'HALFTIME', 'SENT', 'DELIVERED'].includes(s)) {
    cls = 'lx-badge-blue';
  } else if (['FAILED', 'REJECTED', 'INFECTED', 'SUSPENDED', 'DEACTIVATED', 'CANCELLED', 'TERMINATED', 'ABANDONED', 'VOID'].includes(s)) {
    cls = 'lx-badge-red';
  }
  return <span className={`lx-badge ${cls}`}>{s}</span>;
}

export interface Column<T> {
  key: string;
  header: string;
  render: (row: T) => React.ReactNode;
}

export function DataTable<T>({
  columns,
  rows,
  loading,
  emptyText = 'No records found',
  page,
  totalPages,
  onPageChange,
  keyExtractor,
}: {
  columns: Column<T>[];
  rows: T[];
  loading?: boolean;
  emptyText?: string;
  page?: number;
  totalPages?: number;
  onPageChange?: (nextPage: number) => void;
  keyExtractor: (row: T, idx: number) => string;
}) {
  return (
    <div>
      <div className="lx-table-wrap">
        <table className="lx-table">
          <thead>
            <tr>
              {columns.map((c) => (
                <th key={c.key}>{c.header}</th>
              ))}
            </tr>
          </thead>
          <tbody>
            {loading ? (
              <tr>
                <td colSpan={columns.length} style={{ textAlign: 'center', padding: 28 }} className="lx-muted">
                  Loading records...
                </td>
              </tr>
            ) : rows.length === 0 ? (
              <tr>
                <td colSpan={columns.length} style={{ textAlign: 'center', padding: 28 }} className="lx-muted">
                  {emptyText}
                </td>
              </tr>
            ) : (
              rows.map((row, idx) => (
                <tr key={keyExtractor(row, idx)}>
                  {columns.map((c) => (
                    <td key={c.key}>{c.render(row)}</td>
                  ))}
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>
      {typeof page === 'number' && typeof totalPages === 'number' && totalPages > 1 && onPageChange && (
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginTop: 14 }}>
          <span className="lx-muted">
            Page {page + 1} of {totalPages}
          </span>
          <div style={{ display: 'flex', gap: 8 }}>
            <button
              type="button"
              className="lx-btn lx-btn-outline"
              disabled={page <= 0}
              onClick={() => onPageChange(page - 1)}
            >
              <ChevronLeft size={15} /> Prev
            </button>
            <button
              type="button"
              className="lx-btn lx-btn-outline"
              disabled={page + 1 >= totalPages}
              onClick={() => onPageChange(page + 1)}
            >
              Next <ChevronRight size={15} />
            </button>
          </div>
        </div>
      )}
    </div>
  );
}

export function Modal({
  open,
  title,
  onClose,
  children,
}: {
  open: boolean;
  title: string;
  onClose: () => void;
  children: React.ReactNode;
}) {
  if (!open) return null;
  return (
    <div className="lx-modal-backdrop" role="dialog" aria-modal="true" aria-label={title}>
      <div className="lx-modal">
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: 16 }}>
          <h3 style={{ margin: 0, fontSize: 17 }}>{title}</h3>
          <button type="button" className="lx-icon-btn" onClick={onClose} aria-label="Close modal">
            <X size={16} />
          </button>
        </div>
        {children}
      </div>
    </div>
  );
}

export function BarTrendChart({
  title,
  items,
}: {
  title: string;
  items: Array<{ label: string; value: number; color?: string }>;
}) {
  const max = Math.max(1, ...items.map((i) => i.value));
  return (
    <div className="lx-card">
      <div style={{ fontWeight: 700, marginBottom: 14 }}>{title}</div>
      <div style={{ display: 'flex', alignItems: 'flex-end', gap: 12, height: 150, paddingTop: 10 }}>
        {items.map((item) => {
          const pct = Math.round((item.value / max) * 100);
          return (
            <div key={item.label} style={{ flex: 1, display: 'flex', flexDirection: 'column', alignItems: 'center', gap: 6, height: '100%', justifyContent: 'flex-end' }}>
              <span style={{ fontSize: 11, fontWeight: 700, color: '#334155' }}>{item.value}</span>
              <div
                style={{
                  width: '100%',
                  maxWidth: 42,
                  height: `${Math.max(8, pct * 0.72)}%`,
                  borderRadius: '8px 8px 4px 4px',
                  background: item.color || '#3b82f6',
                }}
              />
              <span className="lx-muted" style={{ fontSize: 11, textAlign: 'center' }}>{item.label}</span>
            </div>
          );
        })}
      </div>
    </div>
  );
}

export function DonutDistributionChart({
  title,
  segments,
}: {
  title: string;
  segments: Array<{ label: string; value: number; color: string }>;
}) {
  const total = segments.reduce((acc, s) => acc + Math.max(0, s.value), 0);
  let offset = 0;
  const radius = 44;
  const circ = 2 * Math.PI * radius;

  return (
    <div className="lx-card">
      <div style={{ fontWeight: 700, marginBottom: 14 }}>{title}</div>
      <div style={{ display: 'flex', alignItems: 'center', gap: 24, flexWrap: 'wrap' }}>
        <svg width="120" height="120" viewBox="0 0 120 120" aria-label={title}>
          <circle cx="60" cy="60" r={radius} fill="none" stroke="#f1f5f9" strokeWidth="16" />
          {total > 0 &&
            segments.map((seg) => {
              const frac = Math.max(0, seg.value) / total;
              const len = frac * circ;
              const dashOffset = -offset * circ;
              offset += frac;
              return (
                <circle
                  key={seg.label}
                  cx="60"
                  cy="60"
                  r={radius}
                  fill="none"
                  stroke={seg.color}
                  strokeWidth="16"
                  strokeDasharray={`${len} ${circ - len}`}
                  strokeDashoffset={dashOffset}
                  transform="rotate(-90 60 60)"
                />
              );
            })}
          <text x="60" y="64" textAnchor="middle" fontSize="15" fontWeight="700" fill="#0f172a">
            {total}
          </text>
        </svg>
        <div style={{ display: 'flex', flexDirection: 'column', gap: 8, flex: 1 }}>
          {segments.map((seg) => (
            <div key={seg.label} style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', fontSize: 13 }}>
              <span style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                <span style={{ width: 10, height: 10, borderRadius: 999, background: seg.color }} />
                {seg.label}
              </span>
              <strong>{seg.value}</strong>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}
