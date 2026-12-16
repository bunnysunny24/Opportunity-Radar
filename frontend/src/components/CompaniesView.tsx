import React, { useState } from 'react';
import { Plus, Trash2 } from 'lucide-react';
import type { MonitoredSource, SourceType } from '../types';

interface Props {
  sources: MonitoredSource[];
  onCreate: (payload: Partial<MonitoredSource>) => Promise<void>;
  onToggle: (id: number, enabled: boolean) => Promise<void>;
  onDelete: (id: number) => Promise<void>;
}

export const CompaniesView: React.FC<Props> = ({
  sources,
  onCreate,
  onToggle,
  onDelete,
}) => {
  const [showForm, setShowForm] = useState(false);
  const [companyName, setCompanyName] = useState('');
  const [connectorType, setConnectorType] = useState<SourceType>('GREENHOUSE');
  const [boardToken, setBoardToken] = useState('');
  const [endpointUrl, setEndpointUrl] = useState('');
  const [category, setCategory] = useState('TECH');

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!companyName.trim()) return;
    await onCreate({
      companyName: companyName.trim(),
      connectorType,
      boardToken: boardToken.trim() || undefined,
      endpointUrl: endpointUrl.trim() || '',
      category,
      enabled: true,
      checkIntervalMinutes: 30,
    });
    setCompanyName('');
    setBoardToken('');
    setEndpointUrl('');
    setShowForm(false);
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <div>
          <h2 style={{ margin: 0, fontSize: '1.1rem' }}>
            Monitored Companies &amp; Portals ({sources.length})
          </h2>
          <p style={{ margin: '2px 0 0', fontSize: '0.82rem', color: 'var(--muted)' }}>
            Polled every 30 minutes across Greenhouse, Lever, Workday, RSS, and Career Pages.
          </p>
        </div>
        <button className="btn btn-primary btn-sm" onClick={() => setShowForm(!showForm)}>
          <Plus size={14} /> Add Company / Portal
        </button>
      </div>

      {showForm && (
        <form className="panel grid-2" encType="application/x-www-form-urlencoded" onSubmit={submit}>
          <div className="field">
            <label>Company Name *</label>
            <input
              className="input"
              value={companyName}
              onChange={(e) => setCompanyName(e.target.value)}
              placeholder="e.g., Juspay, Visa, JPMorgan"
              required
            />
          </div>
          <div className="field">
            <label>Connector Type</label>
            <select
              className="select"
              value={connectorType}
              onChange={(e) => setConnectorType(e.target.value as SourceType)}
            >
              <option value="GREENHOUSE">Greenhouse Board</option>
              <option value="LEVER">Lever Board</option>
              <option value="WORKDAY">Workday CXS Endpoint</option>
              <option value="AMAZON_JOBS">Amazon Jobs Search</option>
              <option value="GOOGLE_CAREERS">Google Careers Page</option>
              <option value="CAREER_PAGE">Career Page (HTML / JSON-LD)</option>
              <option value="RSS_FEED">RSS / Atom Feed</option>
            </select>
          </div>
          {(connectorType === 'GREENHOUSE' || connectorType === 'LEVER') && (
            <div className="field">
              <label>Board Token (e.g., stripe, rubrik, cloudflare)</label>
              <input
                className="input"
                value={boardToken}
                onChange={(e) => setBoardToken(e.target.value)}
                placeholder="board token"
              />
            </div>
          )}
          <div className="field">
            <label>Endpoint / Career URL (optional if Board Token given)</label>
            <input
              className="input"
              value={endpointUrl}
              onChange={(e) => setEndpointUrl(e.target.value)}
              placeholder="https://..."
            />
          </div>
          <div className="field">
            <label>Category</label>
            <select className="select" value={category} onChange={(e) => setCategory(e.target.value)}>
              <option value="TECH">Tech &amp; Product</option>
              <option value="FINTECH">Banking &amp; Fintech</option>
              <option value="ENTERPRISE">Engineering &amp; Enterprise</option>
              <option value="STARTUP">Startup</option>
            </select>
          </div>
          <div style={{ display: 'flex', alignItems: 'flex-end', gap: 8, marginBottom: 12 }}>
            <button type="submit" className="btn btn-primary">Add Source</button>
            <button type="button" className="btn" onClick={() => setShowForm(false)}>Cancel</button>
          </div>
        </form>
      )}

      <div className="panel table-wrap desktop-only-table">
        <table>
          <thead>
            <tr>
              <th>Company</th>
              <th>Connector</th>
              <th>Status</th>
              <th>Jobs Last Run</th>
              <th>Enabled</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            {sources.map((s) => (
              <tr key={s.id}>
                <td>
                  <strong>{s.companyName}</strong>
                  <div style={{ fontSize: '0.75rem', color: 'var(--muted)' }}>{s.category}</div>
                </td>
                <td>
                  <span className="tag">{s.connectorType}</span>
                </td>
                <td>
                  <span className={`tag ${s.lastStatus === 'OK' ? 'tag-intern' : ''}`}>
                    {s.lastStatus}
                  </span>
                  {s.lastError && (
                    <div style={{ fontSize: '0.74rem', color: '#fca5a5', maxWidth: 260 }}>
                      {s.lastError}
                    </div>
                  )}
                </td>
                <td>{s.jobsFoundLastRun}</td>
                <td>
                  <input
                    type="checkbox"
                    checked={s.enabled}
                    onChange={(e) => onToggle(s.id, e.target.checked)}
                  />
                </td>
                <td>
                  <button className="btn btn-sm" onClick={() => onDelete(s.id)}>
                    <Trash2 size={13} />
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <div className="mobile-only-cards">
        {sources.map((s) => (
          <div key={s.id} className="job-card">
            <div className="job-card-top">
              <div>
                <div className="job-company-row">
                  <span className="company-avatar">
                    {s.companyName.charAt(0).toUpperCase()}
                  </span>
                  <span className="company-name">{s.companyName}</span>
                  <span className="tag">{s.connectorType}</span>
                  <span className={`tag ${s.lastStatus === 'OK' ? 'tag-intern' : ''}`}>
                    {s.lastStatus}
                  </span>
                </div>
                <div style={{ fontSize: '0.78rem', color: 'var(--muted)', marginTop: 4 }}>
                  {s.category} · {s.jobsFoundLastRun} listings checked last run
                </div>
                {s.lastError && (
                  <div style={{ fontSize: '0.75rem', color: '#fca5a5', marginTop: 4 }}>
                    {s.lastError}
                  </div>
                )}
              </div>
              <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                <input
                  type="checkbox"
                  style={{ width: 18, height: 18, accentColor: 'var(--accent)' }}
                  checked={s.enabled}
                  onChange={(e) => onToggle(s.id, e.target.checked)}
                />
                <button className="btn btn-sm" onClick={() => onDelete(s.id)}>
                  <Trash2 size={13} />
                </button>
              </div>
            </div>
          </div>
        ))}
      </div>
    </div>
  );
};
