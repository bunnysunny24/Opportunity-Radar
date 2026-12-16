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
        <form className="panel grid-2" encType="application/x-www-form-urlencoded" onSubmit={submit}>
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

      <div className="panel table-wrap desktop-only-table">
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

      <div className="mobile-only-cards">
        {applications.map((app) => (
          <div key={app.id} className="job-card">
            <div className="job-card-top">
              <div>
                <div className="job-company-row">
                  <span className="company-avatar">
                    {app.company.charAt(0).toUpperCase()}
                  </span>
                  <span className="company-name">{app.company}</span>
                  <span className="tag">{app.location || 'India'}</span>
                </div>
                <h3 className="job-title">{app.roleTitle}</h3>
              </div>
            </div>
            {app.lastUpdateNote && (
              <p className="job-snippet">{app.lastUpdateNote}</p>
            )}
            <div className="job-actions">
              <select
                className="select"
                style={{ flex: 1, minWidth: 160 }}
                value={app.status}
                onChange={(e) => onUpdateStatus(app.id, e.target.value as ApplicationStatus)}
              >
                {STATUSES.map((s) => (
                  <option key={s} value={s}>
                    {s.replace('_', ' ')}
                  </option>
                ))}
              </select>
              <div className="action-group">
                {app.applyUrl && (
                  <a href={app.applyUrl} target="_blank" rel="noreferrer" className="btn btn-sm">
                    <ExternalLink size={13} /> Portal
                  </a>
                )}
                <button className="btn btn-sm" onClick={() => onDelete(app.id)}>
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
