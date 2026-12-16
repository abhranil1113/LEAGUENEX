import React, { useState } from 'react';
import { useAuth } from '../auth/AuthContext';
import { ApiClientError } from '../api/http';
import { DataTable, StatusBadge } from '../ui/components';
import type { GenericRecord } from '../types/common';

export function SearchPage() {
  const { api } = useAuth();
  const [q, setQ] = useState('');
  const [types, setTypes] = useState('');
  const [rows, setRows] = useState<GenericRecord[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const runSearch = async (targetPage = 0) => {
    setError(null);
    if (q.trim().length < 2) {
      setError('Enter at least 2 characters to search');
      return;
    }
    setLoading(true);
    try {
      const res = await api.ops.search({
        q: q.trim(),
        types: types.trim() || undefined,
        page: targetPage,
        size: 20,
      });
      setRows(res.results.content || []);
      setTotalPages(res.results.totalPages || 0);
      setPage(targetPage);
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Search failed');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="lx-card">
      <h3 style={{ marginTop: 0 }}>Unified Scoped Search</h3>
      {error && <div className="lx-alert lx-alert-error">{error}</div>}
      <form
        onSubmit={(e) => {
          e.preventDefault();
          void runSearch(0);
        }}
        style={{ display: 'flex', gap: 10, marginBottom: 16, flexWrap: 'wrap' }}
      >
        <input
          className="lx-input"
          style={{ flex: 2, minWidth: 220 }}
          value={q}
          onChange={(e) => setQ(e.target.value)}
          placeholder="Search athletes, clubs, teams, or leagues..."
        />
        <select className="lx-select" style={{ flex: 1, minWidth: 160 }} value={types} onChange={(e) => setTypes(e.target.value)}>
          <option value="">All Authorized Types</option>
          <option value="leagues">Leagues</option>
          <option value="clubs">Clubs</option>
          <option value="teams">Teams</option>
          <option value="athletes">Athletes</option>
        </select>
        <button type="submit" className="lx-btn lx-btn-primary">Search</button>
      </form>

      <DataTable
        loading={loading}
        rows={rows}
        page={page}
        totalPages={totalPages}
        onPageChange={(next) => void runSearch(next)}
        keyExtractor={(r) => `${r.type}-${r.id}`}
        columns={[
          { key: 'type', header: 'Type', render: (r) => <StatusBadge status={String(r.type || '')} /> },
          { key: 'name', header: 'Name', render: (r) => <strong>{String(r.name || '')}</strong> },
          { key: 'slug', header: 'Slug', render: (r) => String(r.slug || '—') },
          { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status || '')} /> },
        ]}
      />
    </div>
  );
}
