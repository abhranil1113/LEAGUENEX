import React, { useCallback, useEffect, useState } from 'react';
import {
  ApiClientError,
  DataTable,
  GenericRecord,
  Modal,
  StatusBadge,
  useAuth,
} from '@leaguenex/shared';

export function UsersAndRolesPage() {
  const { api } = useAuth();
  const [users, setUsers] = useState<GenericRecord[]>([]);
  const [roles, setRoles] = useState<GenericRecord[]>([]);
  const [permissions, setPermissions] = useState<GenericRecord[]>([]);
  const [loginAttempts, setLoginAttempts] = useState<GenericRecord[]>([]);
  const [emailFilter, setEmailFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(false);

  const [roleModalUser, setRoleModalUser] = useState<GenericRecord | null>(null);
  const [userDetail, setUserDetail] = useState<GenericRecord | null>(null);
  const [selectedRoleCode, setSelectedRoleCode] = useState('LEAGUE_ADMIN');
  const [rolePerms, setRolePerms] = useState<GenericRecord[]>([]);
  const [replacePermInput, setReplacePermInput] = useState('');
  const [userAssignments, setUserAssignments] = useState<GenericRecord[]>([]);
  const [assignForm, setAssignForm] = useState({ roleCode: 'LEAGUE_ADMIN', organizationId: '' });
  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const [uRes, rRes, pRes, laRes] = await Promise.all([
        api.identity.listUsers({
          email: emailFilter.trim() || undefined,
          status: statusFilter || undefined,
          page,
          size: 15,
        }),
        api.identity.listRoles(),
        api.identity.listPermissions(),
        api.identity.listLoginAttempts({}),
      ]);
      setUsers(uRes.content || []);
      setTotalPages(uRes.totalPages || 0);
      setRoles(rRes || []);
      setPermissions(pRes || []);
      setLoginAttempts((laRes?.content || []).slice(0, 20));
    } catch (error) {
      setErr(error instanceof ApiClientError ? error.message : 'Failed to load identity data');
    } finally {
      setLoading(false);
    }
  }, [api, emailFilter, statusFilter, page]);

  useEffect(() => {
    void load();
  }, [load]);

  const openAssignments = async (u: GenericRecord) => {
    setRoleModalUser(u);
    try {
      const [detail, list] = await Promise.all([
        api.identity.getUser(String(u.id)),
        api.identity.listUserRoleAssignments(String(u.id)),
      ]);
      setUserDetail(detail);
      setUserAssignments(list || []);
    } catch {
      setUserAssignments([]);
    }
  };

  const loadRolePermissions = async (roleCode: string) => {
    setSelectedRoleCode(roleCode);
    try {
      const rp = await api.identity.getRolePermissions(roleCode);
      setRolePerms(rp || []);
      setReplacePermInput((rp || []).map((p) => String(p.code)).join(','));
    } catch {
      setRolePerms([]);
    }
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
      {msg && <div className="lx-alert lx-alert-success">{msg}</div>}
      {err && <div className="lx-alert lx-alert-error">{err}</div>}

      <div className="lx-card">
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 14, flexWrap: 'wrap', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Platform Users</h3>
          <div style={{ display: 'flex', gap: 8 }}>
            <input className="lx-input" style={{ width: 200 }} placeholder="Search email..." value={emailFilter} onChange={(e) => { setEmailFilter(e.target.value); setPage(0); }} />
            <select className="lx-select" style={{ width: 150 }} value={statusFilter} onChange={(e) => { setStatusFilter(e.target.value); setPage(0); }}>
              <option value="">All Statuses</option>
              <option value="ACTIVE">ACTIVE</option>
              <option value="PENDING">PENDING</option>
              <option value="SUSPENDED">SUSPENDED</option>
              <option value="DEACTIVATED">DEACTIVATED</option>
            </select>
          </div>
        </div>

        <DataTable
          loading={loading}
          rows={users}
          page={page}
          totalPages={totalPages}
          onPageChange={setPage}
          keyExtractor={(r) => String(r.id)}
          columns={[
            { key: 'email', header: 'Email', render: (r) => <strong>{String(r.email)}</strong> },
            { key: 'name', header: 'Name', render: (r) => `${String(r.first_name || '')} ${String(r.last_name || '')}` },
            { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
            {
              key: 'actions',
              header: 'Actions',
              render: (r) => (
                <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                  <button type="button" className="lx-btn lx-btn-outline" onClick={() => void openAssignments(r)}>
                    Details & Roles
                  </button>
                  <button
                    type="button"
                    className="lx-btn lx-btn-outline"
                    onClick={() => void api.identity.updateUserStatus(String(r.id), 'SUSPENDED').then(load)}
                  >
                    Suspend
                  </button>
                  {r.status !== 'ACTIVE' ? (
                    <button
                      type="button"
                      className="lx-btn lx-btn-gold"
                      onClick={() => void api.identity.activateUser(String(r.id)).then(load)}
                    >
                      Activate
                    </button>
                  ) : (
                    <button
                      type="button"
                      className="lx-btn lx-btn-danger"
                      onClick={() => void api.identity.deactivateUser(String(r.id)).then(load)}
                    >
                      Deactivate
                    </button>
                  )}
                  <button
                    type="button"
                    className="lx-btn lx-btn-danger"
                    onClick={() => void api.identity.softDeleteUser(String(r.id)).then(load)}
                  >
                    Delete
                  </button>
                </div>
              ),
            },
          ]}
        />
      </div>

      <div className="lx-grid-2">
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>System Roles ({roles.length}) & Permissions ({permissions.length})</h3>
          <DataTable
            rows={roles}
            keyExtractor={(r) => String(r.id || r.code)}
            columns={[
              {
                key: 'code',
                header: 'Code',
                render: (r) => (
                  <button type="button" className="lx-btn lx-btn-outline" onClick={() => void loadRolePermissions(String(r.code))}>
                    {String(r.code)}
                  </button>
                ),
              },
              { key: 'name', header: 'Name', render: (r) => String(r.name) },
              { key: 'sys', header: 'System', render: (r) => <StatusBadge status={r.is_system ? 'SYSTEM' : 'CUSTOM'} /> },
            ]}
          />
          {rolePerms.length > 0 && (
            <div style={{ marginTop: 12 }}>
              <strong>Permissions for {selectedRoleCode} ({rolePerms.length}):</strong>
              <div style={{ display: 'flex', gap: 6, marginTop: 6 }}>
                <input className="lx-input" value={replacePermInput} onChange={(e) => setReplacePermInput(e.target.value)} placeholder="Comma-separated permission codes" />
                <button
                  type="button"
                  className="lx-btn lx-btn-outline"
                  onClick={async () => {
                    setErr(null);
                    try {
                      await api.identity.replaceRolePermissions(selectedRoleCode, replacePermInput.split(',').map((s) => s.trim()).filter(Boolean));
                      setMsg('Role permissions updated');
                      await loadRolePermissions(selectedRoleCode);
                    } catch (error) {
                      setErr(error instanceof ApiClientError ? error.message : 'Cannot modify system role permissions');
                    }
                  }}
                >
                  Replace
                </button>
              </div>
            </div>
          )}
        </div>

        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Recent Login Attempts</h3>
          <DataTable
            rows={loginAttempts}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'email', header: 'Email', render: (r) => String(r.email || '') },
              { key: 'ip', header: 'IP', render: (r) => String(r.ip_address || '') },
              { key: 'ok', header: 'Outcome', render: (r) => <StatusBadge status={r.success ? 'ACTIVE' : 'FAILED'} /> },
            ]}
          />
        </div>
      </div>

      <Modal open={Boolean(roleModalUser)} title={`Role Assignments: ${String(roleModalUser?.email || '')}`} onClose={() => setRoleModalUser(null)}>
        <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
          {userDetail && (
            <div className="lx-muted" style={{ fontSize: 12 }}>
              User ID: {String(userDetail.id)} • Status: {String(userDetail.status)}
            </div>
          )}
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              if (!roleModalUser) return;
              setErr(null);
              try {
                await api.identity.assignUserRole(String(roleModalUser.id), {
                  roleCode: assignForm.roleCode,
                  organizationId: assignForm.organizationId.trim() || undefined,
                });
                setMsg('Role assigned');
                const updated = await api.identity.listUserRoleAssignments(String(roleModalUser.id));
                setUserAssignments(updated || []);
              } catch (error) {
                setErr(error instanceof ApiClientError ? error.message : 'Role assignment failed');
              }
            }}
            style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}
          >
            <select className="lx-select" style={{ flex: 1 }} value={assignForm.roleCode} onChange={(e) => setAssignForm({ ...assignForm, roleCode: e.target.value })}>
              {roles.map((r) => (
                <option key={String(r.code)} value={String(r.code)}>{String(r.code)}</option>
              ))}
            </select>
            <input
              className="lx-input"
              style={{ flex: 1 }}
              placeholder="Organization UUID (optional for SUPER_ADMIN)"
              value={assignForm.organizationId}
              onChange={(e) => setAssignForm({ ...assignForm, organizationId: e.target.value })}
            />
            <button type="submit" className="lx-btn lx-btn-primary">Assign</button>
          </form>

          <DataTable
            rows={userAssignments}
            keyExtractor={(a) => String(a.id)}
            columns={[
              { key: 'role', header: 'Role', render: (a) => <strong>{String(a.role_code)}</strong> },
              { key: 'scope', header: 'Org Scope', render: (a) => String(a.organization_id || 'GLOBAL') },
              {
                key: 'act',
                header: 'Action',
                render: (a) => (
                  <div style={{ display: 'flex', gap: 6 }}>
                    <button
                      type="button"
                      className="lx-btn lx-btn-outline"
                      onClick={async () => {
                        if (!roleModalUser) return;
                        await api.identity.expireUserRoleAssignment(String(roleModalUser.id), String(a.id));
                        const updated = await api.identity.listUserRoleAssignments(String(roleModalUser.id));
                        setUserAssignments(updated || []);
                      }}
                    >
                      Expire
                    </button>
                    <button
                      type="button"
                      className="lx-btn lx-btn-danger"
                      onClick={async () => {
                        if (!roleModalUser) return;
                        await api.identity.removeUserRoleAssignment(String(roleModalUser.id), String(a.id));
                        setUserAssignments((prev) => prev.filter((item) => item.id !== a.id));
                      }}
                    >
                      Remove
                    </button>
                  </div>
                ),
              },
            ]}
          />
        </div>
      </Modal>
    </div>
  );
}
