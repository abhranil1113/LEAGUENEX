import React, { useCallback, useEffect, useState } from 'react';
import { ApiClientError, DataTable, GenericRecord, StatusBadge, useAuth } from '@leaguenex/shared';

export function ContractsAndTransfersPage() {
  const { api, stomp } = useAuth();
  const [contracts, setContracts] = useState<GenericRecord[]>([]);
  const [transfers, setTransfers] = useState<GenericRecord[]>([]);
  const [selectedContractId, setSelectedContractId] = useState('');
  const [contractDetail, setContractDetail] = useState<GenericRecord | null>(null);
  const [contractSalaryEdit, setContractSalaryEdit] = useState('');
  const [contractDocFileId, setContractDocFileId] = useState('');
  const [contractDocMeta, setContractDocMeta] = useState<GenericRecord[] | null>(null);

  const [selectedTransferId, setSelectedTransferId] = useState('');
  const [transferDetail, setTransferDetail] = useState<GenericRecord | null>(null);
  const [transferHistory, setTransferHistory] = useState<GenericRecord[]>([]);
  const [transferApprovals, setTransferApprovals] = useState<GenericRecord[]>([]);

  const [contractForm, setContractForm] = useState({ athleteId: '', teamId: '', contractNumber: '', startDate: '', salaryAmount: '' });
  const [transferForm, setTransferForm] = useState({ athleteId: '', fromTeamId: '', toTeamId: '', transferType: 'PERMANENT', transferFee: '' });
  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      const [c, t] = await Promise.all([
        api.regContractTransfer.listContracts({ page: 0, size: 25 }),
        api.regContractTransfer.listTransfers({ page: 0, size: 25 }),
      ]);
      setContracts(c.content || []);
      setTransfers(t.content || []);
    } catch (error) {
      setErr(error instanceof ApiClientError ? error.message : 'Unable to load contracts & transfers');
    }
  }, [api]);

  const loadContractDetail = useCallback(async (id: string) => {
    if (!id) return;
    const [detail, doc] = await Promise.all([
      api.regContractTransfer.getContract(id),
      api.regContractTransfer.getContractDocument(id).catch(() => null),
    ]);
    setContractDetail(detail);
    setContractSalaryEdit(String(detail.salaryAmount ?? ''));
    setContractDocMeta(doc);
  }, [api]);

  const loadTransferDetail = useCallback(async (id: string) => {
    if (!id) return;
    const [detail, hist, appr] = await Promise.all([
      api.regContractTransfer.getTransfer(id),
      api.regContractTransfer.getTransferHistory(id).catch(() => []),
      api.regContractTransfer.getTransferApprovals(id).catch(() => []),
    ]);
    setTransferDetail(detail);
    setTransferHistory(Array.isArray(hist) ? hist : []);
    setTransferApprovals(Array.isArray(appr) ? appr : []);
  }, [api]);

  useEffect(() => {
    void load();
    const unsub = stomp.subscribeUserTransfers(() => {
      void load();
    });
    return () => unsub();
  }, [load, stomp]);

  useEffect(() => {
    if (selectedContractId) void loadContractDetail(selectedContractId);
  }, [selectedContractId, loadContractDetail]);

  useEffect(() => {
    if (selectedTransferId) void loadTransferDetail(selectedTransferId);
  }, [selectedTransferId, loadTransferDetail]);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
      {msg && <div className="lx-alert lx-alert-success">{msg}</div>}
      {err && <div className="lx-alert lx-alert-error">{err}</div>}

      <div className="lx-grid-2">
        <form
          className="lx-card"
          onSubmit={async (e) => {
            e.preventDefault();
            setErr(null);
            try {
              await api.regContractTransfer.createContract({
                athleteId: contractForm.athleteId,
                teamId: contractForm.teamId,
                contractNumber: contractForm.contractNumber,
                startDate: contractForm.startDate,
                salaryAmount: contractForm.salaryAmount ? Number(contractForm.salaryAmount) : undefined,
              }, `cnt-${Date.now()}`);
              setMsg('Contract draft created');
              await load();
            } catch (error) {
              setErr(error instanceof ApiClientError ? error.message : 'Contract creation failed');
            }
          }}
          style={{ display: 'flex', flexDirection: 'column', gap: 10 }}
        >
          <h3 style={{ margin: 0 }}>Create Player Contract</h3>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }}>
            <input className="lx-input" placeholder="Athlete UUID" value={contractForm.athleteId} onChange={(e) => setContractForm({ ...contractForm, athleteId: e.target.value })} required />
            <input className="lx-input" placeholder="Team UUID" value={contractForm.teamId} onChange={(e) => setContractForm({ ...contractForm, teamId: e.target.value })} required />
          </div>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 1fr', gap: 8 }}>
            <input className="lx-input" placeholder="Contract #" value={contractForm.contractNumber} onChange={(e) => setContractForm({ ...contractForm, contractNumber: e.target.value })} required />
            <input type="date" className="lx-input" value={contractForm.startDate} onChange={(e) => setContractForm({ ...contractForm, startDate: e.target.value })} required />
            <input type="number" className="lx-input" placeholder="Salary" value={contractForm.salaryAmount} onChange={(e) => setContractForm({ ...contractForm, salaryAmount: e.target.value })} />
          </div>
          <button type="submit" className="lx-btn lx-btn-primary">Create Contract</button>
        </form>

        <form
          className="lx-card"
          onSubmit={async (e) => {
            e.preventDefault();
            setErr(null);
            try {
              await api.regContractTransfer.createTransfer({
                athleteId: transferForm.athleteId,
                fromTeamId: transferForm.fromTeamId || undefined,
                toTeamId: transferForm.toTeamId,
                transferType: transferForm.transferType,
                transferFee: transferForm.transferFee ? Number(transferForm.transferFee) : undefined,
              }, `trf-${Date.now()}`);
              setMsg('Transfer initiated');
              await load();
            } catch (error) {
              setErr(error instanceof ApiClientError ? error.message : 'Transfer request failed');
            }
          }}
          style={{ display: 'flex', flexDirection: 'column', gap: 10 }}
        >
          <h3 style={{ margin: 0 }}>Request Player Transfer</h3>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 1fr', gap: 8 }}>
            <input className="lx-input" placeholder="Athlete UUID" value={transferForm.athleteId} onChange={(e) => setTransferForm({ ...transferForm, athleteId: e.target.value })} required />
            <input className="lx-input" placeholder="From Team UUID (opt)" value={transferForm.fromTeamId} onChange={(e) => setTransferForm({ ...transferForm, fromTeamId: e.target.value })} />
            <input className="lx-input" placeholder="To Team UUID" value={transferForm.toTeamId} onChange={(e) => setTransferForm({ ...transferForm, toTeamId: e.target.value })} required />
          </div>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }}>
            <select className="lx-select" value={transferForm.transferType} onChange={(e) => setTransferForm({ ...transferForm, transferType: e.target.value })}>
              <option value="PERMANENT">PERMANENT</option>
              <option value="LOAN">LOAN</option>
              <option value="FREE_AGENT">FREE_AGENT</option>
              <option value="EMERGENCY">EMERGENCY</option>
            </select>
            <input type="number" className="lx-input" placeholder="Transfer Fee" value={transferForm.transferFee} onChange={(e) => setTransferForm({ ...transferForm, transferFee: e.target.value })} />
          </div>
          <button type="submit" className="lx-btn lx-btn-primary">Create Transfer</button>
        </form>
      </div>

      <div className="lx-grid-2">
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Player Contracts ({contracts.length})</h3>
          <DataTable
            rows={contracts}
            keyExtractor={(r) => String(r.id)}
            columns={[
              {
                key: 'num',
                header: 'Contract #',
                render: (r) => (
                  <button type="button" className="lx-btn lx-btn-outline" onClick={() => setSelectedContractId(String(r.id))}>
                    {String(r.contractNumber)}
                  </button>
                ),
              },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.contractStatus)} /> },
              {
                key: 'act',
                header: 'Lifecycle',
                render: (r) => r.contractStatus === 'DRAFT' ? (
                  <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.regContractTransfer.activateContract(String(r.id)).then(load)}>Activate</button>
                ) : r.contractStatus === 'ACTIVE' ? (
                  <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.regContractTransfer.terminateContract(String(r.id), 'Terminated').then(load)}>Terminate</button>
                ) : '—',
              },
            ]}
          />
        </div>

        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Transfers ({transfers.length})</h3>
          <DataTable
            rows={transfers}
            keyExtractor={(r) => String(r.id)}
            columns={[
              {
                key: 'type',
                header: 'Type',
                render: (r) => (
                  <button type="button" className="lx-btn lx-btn-outline" onClick={() => setSelectedTransferId(String(r.id))}>
                    {String(r.transferType)}
                  </button>
                ),
              },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              {
                key: 'act',
                header: 'Workflow',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                    {r.status === 'REQUESTED' && (
                      <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.regContractTransfer.submitTransfer(String(r.id)).then(load)}>Submit</button>
                    )}
                    {r.status === 'UNDER_REVIEW' && (
                      <>
                        <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.regContractTransfer.approveTransfer(String(r.id)).then(load)}>Approve</button>
                        <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.regContractTransfer.rejectTransfer(String(r.id), 'Rejected', `rej-${Date.now()}`).then(load)}>Reject</button>
                      </>
                    )}
                    {r.status === 'APPROVED' && (
                      <button type="button" className="lx-btn lx-btn-primary" onClick={() => void api.regContractTransfer.completeTransfer(String(r.id)).then(load)}>Complete</button>
                    )}
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.regContractTransfer.cancelTransfer(String(r.id)).then(load)}>Cancel</button>
                  </div>
                ),
              },
            ]}
          />
        </div>
      </div>

      {selectedContractId && contractDetail && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
          <h3 style={{ margin: 0 }}>Contract Detail: {String(contractDetail.contractNumber)}</h3>
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              await api.regContractTransfer.updateContract(selectedContractId, { salaryAmount: Number(contractSalaryEdit) });
              setMsg('Contract updated');
              await loadContractDetail(selectedContractId);
            }}
            style={{ display: 'flex', gap: 8 }}
          >
            <input type="number" className="lx-input" style={{ maxWidth: 200 }} placeholder="Salary Amount" value={contractSalaryEdit} onChange={(e) => setContractSalaryEdit(e.target.value)} />
            <button type="submit" className="lx-btn lx-btn-primary">Update Salary</button>
          </form>
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              await api.regContractTransfer.uploadContractDocument(selectedContractId, { fileUploadId: contractDocFileId });
              setContractDocFileId('');
              setMsg('Contract document linked');
              await loadContractDetail(selectedContractId);
            }}
            style={{ display: 'flex', gap: 8 }}
          >
            <input className="lx-input" placeholder="Signed File Upload UUID" value={contractDocFileId} onChange={(e) => setContractDocFileId(e.target.value)} required />
            <button type="submit" className="lx-btn lx-btn-outline">Attach Document</button>
          </form>
          <div className="lx-muted" style={{ fontSize: 12 }}>Document: {contractDocMeta ? JSON.stringify(contractDocMeta) : 'None attached'}</div>
        </div>
      )}

      {selectedTransferId && transferDetail && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
          <h3 style={{ margin: 0 }}>Transfer Audit: {String(transferDetail.id).slice(0, 8)}</h3>
          <div className="lx-muted" style={{ fontSize: 12 }}>
            History entries: {transferHistory.length} • Approvals: {transferApprovals.length}
          </div>
        </div>
      )}
    </div>
  );
}
