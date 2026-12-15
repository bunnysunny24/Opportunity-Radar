import React, { useState } from 'react';
import { ExternalLink, Plus, Trash2 } from 'lucide-react';
import type { ApplicationStatus, TrackedApplication } from '../types';

const STATUSES: ApplicationStatus[] = [
  'INTERESTED',
  'SAVED',
  'APPLIED',
  'ASSESSMENT',
  'INTERVIEW',
  'UNDER_CONSIDERATION',
  'OFFER',
  'REJECTED',
  'WITHDRAWN',
];

interface Props {
  applications: TrackedApplication[];
  onCreate: (payload: Partial<TrackedApplication>) => Promise<void>;
  onUpdateStatus: (id: number, status: ApplicationStatus) => Promise<void>;
  onDelete: (id: number) => Promise<void>;
}

export const ApplicationsView: React.FC<Props> = ({
  applications,
  onCreate,
  onUpdateStatus,
  onDelete,
}) => {
  const [company, setCompany] = useState('');
  const [roleTitle, setRoleTitle] = useState('');
  const [location, setLocation] = useState('');
  const [applyUrl, setApplyUrl] = useState('');
  const [status, setStatus] = useState<ApplicationStatus>('APPLIED');
  const [showForm, setShowForm] = useState(false);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!company.trim() || !roleTitle.trim()) return;
    await onCreate({
      company: company.trim(),
      roleTitle: roleTitle.trim(),
      location: location.trim() || 'India',
      applyUrl: applyUrl.trim() || undefined,
      status,
      source: 'Manual entry',
      lastUpdateNote: 'Added to My Applications',
    });
    setCompany('');
    setRoleTitle('');
    setLocation('');
    setApplyUrl('');
    setShowForm(false);
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <div>
          <h2 style={{ margin: 0, fontSize: '1.1rem' }}>My Applications ({applications.length})</h2>
          <p style={{ margin: '2px 0 0', fontSize: '0.82rem', color: 'var(--muted)' }}>
            Tracked separately from new job discoveries. Syncs automatically when Gmail IMAP is enabled.
          </p>
        </div>
        <button className="btn btn-primary btn-sm" onClick={() => setShowForm(!showForm)}>
          <Plus size={14} /> Add Application
        </button>
      </div>

      {showForm && (
        <form className="panel grid-2" onSubmit={submit}>
          <div className="field">
            <label>Company *</label>
            <input className="input" value={company} onChange={(e) => setCompany(e.target.value)} required />
          </div>
          <div className="field">
            <label>Role *</label>
            <input className="input" value={roleTitle} onChange={(e) => setRoleTitle(e.target.value)} required />
          </div>
          <div className="field">
            <label>Location</label>
            <input className="input" value={location} onChange={(e) => setLocation(e.target.value)} />
          </div>
          <div className="field">
            <label>Status</label>
            <select
              className="select"
              value={status}
              onChange={(e) => setStatus(e.target.value as ApplicationStatus)}
            >
              {STATUSES.map((s) => (
                <option key={s} value={s}>
                  {s.replace('_', ' ')}
                </option>
              ))}
            </select>
          </div>
          <div className="field">
            <label>Portal / Apply URL</label>
            <input className="input" value={applyUrl} onChange={(e) => setApplyUrl(e.target.value)} />
          </div>
          <div style={{ display: 'flex', alignItems: 'flex-end', gap: 8, marginBottom: 12 }}>
            <button type="submit" className="btn btn-primary">Save</button>
            <button type="button" className="btn" onClick={() => setShowForm(false)}>Cancel</button>
          </div>
        </form>
      )}

      <div className="panel table-wrap">
        <table>
          <thead>
            <tr>
              <th>Company</th>
              <th>Role</th>
              <th>Status</th>
              <th>Source / Latest Update</th>
              <th>Actions</th>
            </tr>
          </thead>
          <tbody>
            {applications.map((app) => (
              <tr key={app.id}>
                <td>
                  <strong>{app.company}</strong>
                  <div style={{ fontSize: '0.76rem', color: 'var(--muted)' }}>{app.location}</div>
                </td>
                <td>{app.roleTitle}</td>
                <td>
                  <select
                    className="select"
                    style={{ width: 175, padding: '5px 8px' }}
                    value={app.status}
                    onChange={(e) => onUpdateStatus(app.id, e.target.value as ApplicationStatus)}
                  >
                    {STATUSES.map((s) => (
                      <option key={s} value={s}>
                        {s.replace('_', ' ')}
                      </option>
                    ))}
                  </select>
                </td>
                <td>
                  <div style={{ fontSize: '0.82rem' }}>{app.lastUpdateNote || '—'}</div>
                  <div style={{ fontSize: '0.75rem', color: 'var(--muted)' }}>
                    {app.source || 'Portal'}
                  </div>
                </td>
                <td>
                  <div style={{ display: 'flex', gap: 6 }}>
                    {app.applyUrl && (
                      <a
                        href={app.applyUrl}
                        target="_blank"
                        rel="noreferrer"
                        className="btn btn-sm"
                        title="Open portal"
                      >
                        <ExternalLink size={13} />
                      </a>
                    )}
                    <button
                      className="btn btn-sm"
                      onClick={() => onDelete(app.id)}
                      title="Delete application"
                    >
                      <Trash2 size={13} />
                    </button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
};
