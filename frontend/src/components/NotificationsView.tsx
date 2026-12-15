import React from 'react';
import { Check, CheckCircle2, ExternalLink, Mail } from 'lucide-react';
import type { NotificationEvent } from '../types';

interface Props {
  notifications: NotificationEvent[];
  onMarkRead: (id: number) => Promise<void>;
  onMarkAllRead: () => Promise<void>;
}

export const NotificationsView: React.FC<Props> = ({
  notifications,
  onMarkRead,
  onMarkAllRead,
}) => {
  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <div>
          <h2 style={{ margin: 0, fontSize: '1.1rem' }}>Notifications &amp; Email Alerts</h2>
          <p style={{ margin: '2px 0 0', fontSize: '0.82rem', color: 'var(--muted)' }}>
            New openings, application updates, and daily digests.
          </p>
        </div>
        <button className="btn btn-sm" onClick={onMarkAllRead}>
          <Check size={14} /> Mark all read
        </button>
      </div>

      {notifications.length === 0 ? (
        <div className="empty-state">
          No notifications yet. New openings discovered during 30-minute refreshes will appear here.
        </div>
      ) : (
        <div className="feed-list">
          {notifications.map((n) => (
            <div
              key={n.id}
              className="job-card"
              style={{
                borderColor: n.readFlag ? 'var(--border)' : 'var(--accent)',
                opacity: n.readFlag ? 0.82 : 1,
              }}
            >
              <div className="job-card-top">
                <div>
                  <div className="job-company-row">
                    <span className="tag">{n.type.replace('_', ' ')}</span>
                    {n.emailSent && (
                      <span className="tag tag-intern">
                        <Mail size={11} style={{ marginRight: 4 }} /> Emailed
                      </span>
                    )}
                    {!n.readFlag && <span className="tag tag-match">Unread</span>}
                  </div>
                  <h4 style={{ margin: '4px 0 2px', fontSize: '0.96rem' }}>{n.title}</h4>
                  <p style={{ margin: 0, fontSize: '0.83rem', color: 'var(--muted)' }}>
                    {n.message}
                  </p>
                </div>
                <span style={{ fontSize: '0.76rem', color: 'var(--muted)' }}>
                  {new Date(n.createdAt).toLocaleString()}
                </span>
              </div>
              <div className="job-actions">
                <div className="action-group">
                  {n.applyUrl && (
                    <a
                      href={n.applyUrl}
                      target="_blank"
                      rel="noreferrer"
                      className="btn btn-primary btn-sm"
                    >
                      Open Link <ExternalLink size={13} />
                    </a>
                  )}
                  {!n.readFlag && (
                    <button className="btn btn-sm" onClick={() => onMarkRead(n.id)}>
                      <CheckCircle2 size={13} /> Mark read
                    </button>
                  )}
                </div>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
};
