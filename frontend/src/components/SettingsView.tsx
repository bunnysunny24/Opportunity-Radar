import React, { useState } from 'react';
import { Bell, Mail, RefreshCw, Save } from 'lucide-react';
import type { FeedMode, RadarSettings } from '../types';

interface Props {
  settings: RadarSettings;
  onSave: (settings: RadarSettings) => Promise<void>;
  onTestEmail: (email: string) => Promise<{ sent: boolean; recipient: string }>;
  onSyncGmail: (appPassword?: string) => Promise<{
    emailsScanned: number;
    applicationsUpdated: number;
    note: string;
  }>;
  onTestDesktopPopup: () => void;
}

export const SettingsView: React.FC<Props> = ({
  settings,
  onSave,
  onTestEmail,
  onSyncGmail,
  onTestDesktopPopup,
}) => {
  const [form, setForm] = useState<RadarSettings>(settings);
  const [gmailAppPassword, setGmailAppPassword] = useState('');
  const [statusMsg, setStatusMsg] = useState('');
  const [saving, setSaving] = useState(false);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      await onSave(form);
      setStatusMsg('Settings saved.');
    } finally {
      setSaving(false);
    }
  };

  const handleTestEmail = async () => {
    const res = await onTestEmail(form.alertEmail || form.gmailEmail);
    setStatusMsg(
      res.sent
        ? `Test email sent to ${res.recipient}`
        : 'SMTP not configured yet. Set RADAR_GMAIL_EMAIL and RADAR_GMAIL_APP_PASSWORD in backend environment.'
    );
  };

  const handleSyncGmail = async () => {
    const res = await onSyncGmail(gmailAppPassword);
    setStatusMsg(
      `Gmail sync: scanned ${res.emailsScanned} emails, updated ${res.applicationsUpdated} applications (${res.note}).`
    );
  };

  return (
    <form className="grid-2" onSubmit={handleSave}>
      <div className="panel">
        <h3 style={{ marginTop: 0 }}>Feed &amp; Discovery Preferences</h3>

        <div className="field">
          <label>Default Feed Ordering</label>
          <select
            className="select"
            value={form.feedMode}
            onChange={(e) => setForm({ ...form, feedMode: e.target.value as FeedMode })}
          >
            <option value="ALL_NEWEST_FIRST">All discovered jobs &amp; internships (newest first)</option>
            <option value="MATCHED_FIRST">All jobs, best 2027 matches first</option>
            <option value="MATCHED_ONLY">Only jobs matching my profile</option>
          </select>
        </div>

        <div className="field">
          <label>Target Graduation Year</label>
          <input
            type="number"
            className="input"
            value={form.targetGraduationYear}
            onChange={(e) =>
              setForm({ ...form, targetGraduationYear: Number(e.target.value) || 2027 })
            }
          />
        </div>

        <div className="field">
          <label>Refresh Interval (minutes)</label>
          <input
            type="number"
            min={5}
            max={1440}
            className="input"
            value={form.refreshIntervalMinutes}
            onChange={(e) =>
              setForm({ ...form, refreshIntervalMinutes: Number(e.target.value) || 30 })
            }
          />
        </div>

        <div className="field">
          <label>Preferred Locations</label>
          <input
            className="input"
            value={form.preferredLocations}
            onChange={(e) => setForm({ ...form, preferredLocations: e.target.value })}
          />
        </div>

        <div className="field">
          <label>Preferred Roles &amp; Keywords</label>
          <textarea
            className="textarea"
            rows={2}
            value={form.preferredRoles}
            onChange={(e) => setForm({ ...form, preferredRoles: e.target.value })}
          />
        </div>

        <label className="checkbox-row">
          <input
            type="checkbox"
            checked={form.indiaOnly}
            onChange={(e) => setForm({ ...form, indiaOnly: e.target.checked })}
          />
          Only India locations (Bengaluru, Hyderabad, Chennai, Pune, Remote - India)
        </label>

        <label className="checkbox-row">
          <input
            type="checkbox"
            checked={form.internAnd2027Only}
            onChange={(e) => setForm({ ...form, internAnd2027Only: e.target.checked })}
          />
          Only Internships, Apprenticeships &amp; 2027 Passout / New Grad roles
        </label>

        <label className="checkbox-row">
          <input
            type="checkbox"
            checked={form.includeAllTechRoles}
            onChange={(e) => setForm({ ...form, includeAllTechRoles: e.target.checked })}
          />
          Include all relevant 2027 tech roles (AI/ML, Data, Analyst, Apprentice, SWE)
        </label>
      </div>

      <div className="panel">
        <h3 style={{ marginTop: 0 }}>Notifications &amp; Gmail Sync</h3>

        <label className="checkbox-row">
          <input
            type="checkbox"
            checked={form.desktopPushEnabled}
            onChange={(e) => setForm({ ...form, desktopPushEnabled: e.target.checked })}
          />
          Windows / Browser Desktop Pop-Up Notifications
        </label>

        <label className="checkbox-row">
          <input
            type="checkbox"
            checked={form.emailAlertsEnabled}
            onChange={(e) => setForm({ ...form, emailAlertsEnabled: e.target.checked })}
          />
          Email alerts for new matching openings
        </label>

        <label className="checkbox-row">
          <input
            type="checkbox"
            checked={form.dailyDigestEnabled}
            onChange={(e) => setForm({ ...form, dailyDigestEnabled: e.target.checked })}
          />
          Daily 8:00 AM consolidated email digest
        </label>

        <div className="field">
          <label>Alert Email Address</label>
          <input
            type="email"
            className="input"
            value={form.alertEmail}
            onChange={(e) => setForm({ ...form, alertEmail: e.target.value })}
            placeholder="your-email@gmail.com"
          />
        </div>

        <label className="checkbox-row">
          <input
            type="checkbox"
            checked={form.gmailImapEnabled}
            onChange={(e) => setForm({ ...form, gmailImapEnabled: e.target.checked })}
          />
          Enable Gmail Inbox Sync (job alerts &amp; application updates)
        </label>

        <div className="field">
          <label>Connected Gmail Address</label>
          <input
            type="email"
            className="input"
            value={form.gmailEmail}
            onChange={(e) => setForm({ ...form, gmailEmail: e.target.value })}
            placeholder="your-email@gmail.com"
          />
        </div>

        <div className="field">
          <label>One-Time Sync App Password (optional, never stored)</label>
          <input
            type="password"
            className="input"
            value={gmailAppPassword}
            onChange={(e) => setGmailAppPassword(e.target.value)}
            placeholder="16-char Google App Password"
          />
        </div>

        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, marginTop: 12 }}>
          <button type="submit" className="btn btn-primary" disabled={saving}>
            <Save size={14} /> {saving ? 'Saving...' : 'Save Settings'}
          </button>
          <button type="button" className="btn" onClick={handleTestEmail}>
            <Mail size={14} /> Test Email
          </button>
          <button type="button" className="btn" onClick={handleSyncGmail}>
            <RefreshCw size={14} /> Sync Gmail Now
          </button>
          <button type="button" className="btn" onClick={onTestDesktopPopup}>
            <Bell size={14} /> Test Popup
          </button>
        </div>

        {statusMsg && (
          <p style={{ marginTop: 12, fontSize: '0.83rem', color: '#93c5fd' }}>{statusMsg}</p>
        )}
      </div>
    </form>
  );
};
