import React, { useState } from 'react';
import { Bell, Mail, RefreshCw, Save, Send, Smartphone } from 'lucide-react';
import type { FeedMode, RadarSettings } from '../types';

interface Props {
  settings: RadarSettings;
  onSave: (settings: RadarSettings) => Promise<void>;
  onTestEmail: (payload: {
    email: string;
    gmailEmail?: string;
    gmailAppPassword?: string;
    resendApiKey?: string;
  }) => Promise<{ sent: boolean; recipient: string; error?: string }>;
  onEnableAppPush: () => Promise<boolean>;
  onTestAppPush: () => Promise<{ sentCount: number; subscriberCount: number }>;
  onTestNtfy: (serverUrl: string, topic: string) => Promise<{ sent: boolean; topic: string }>;
  onTestTelegram: (chatId: string, botToken?: string) => Promise<{ sent: boolean; chatId: string }>;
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
  onEnableAppPush,
  onTestAppPush,
  onTestNtfy,
  onTestTelegram,
  onSyncGmail,
  onTestDesktopPopup,
}) => {
  const [form, setForm] = useState<RadarSettings>(settings);
  const [gmailAppPassword, setGmailAppPassword] = useState('');
  const [resendApiKey, setResendApiKey] = useState('');
  const [telegramBotToken, setTelegramBotToken] = useState('');
  const [statusMsg, setStatusMsg] = useState('');
  const [saving, setSaving] = useState(false);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      await onSave({
        ...form,
        gmailAppPassword: gmailAppPassword.trim() || undefined,
        resendApiKey: resendApiKey.trim() || undefined,
      });
      setStatusMsg('Settings saved.');
    } finally {
      setSaving(false);
    }
  };

  const handleTestEmail = async () => {
    const res = await onTestEmail({
      email: form.alertEmail || form.gmailEmail,
      gmailEmail: form.gmailEmail,
      gmailAppPassword: gmailAppPassword.trim() || undefined,
      resendApiKey: resendApiKey.trim() || undefined,
    });
    setStatusMsg(
      res.sent
        ? `Test email sent to ${res.recipient}! Check your inbox.`
        : `Email failed: ${res.error || 'Unknown error'}`
    );
  };

  const handleEnableAndTestAppPush = async () => {
    const ok = await onEnableAppPush();
    if (!ok) {
      setStatusMsg(
        'Allow notifications in your browser/phone prompt (and on iPhone install the app via Share → Add to Home Screen first).'
      );
      return;
    }
    const res = await onTestAppPush();
    setStatusMsg(
      res.sentCount > 0
        ? `App push sent directly to ${res.sentCount} subscribed device(s) — no third-party app needed!`
        : `Subscribed (${res.subscriberCount} device), but push delivery returned 0.`
    );
  };

  const handleTestNtfy = async () => {
    if (!form.ntfyTopic.trim()) {
      setStatusMsg('Enter a private ntfy topic name first.');
      return;
    }
    const res = await onTestNtfy(form.ntfyServerUrl || 'https://ntfy.sh', form.ntfyTopic.trim());
    setStatusMsg(
      res.sent
        ? `Urgent phone push sent to ntfy topic "${res.topic}".`
        : 'Failed to reach ntfy server.'
    );
  };

  const handleTestTelegram = async () => {
    if (!form.telegramChatId.trim()) {
      setStatusMsg('Enter your Telegram Chat ID first.');
      return;
    }
    const res = await onTestTelegram(form.telegramChatId.trim(), telegramBotToken);
    setStatusMsg(
      res.sent
        ? `Telegram push sent to chat ${res.chatId}!`
        : 'Telegram failed. Verify Bot Token and /start.'
    );
  };

  const handleSyncGmail = async () => {
    const res = await onSyncGmail(gmailAppPassword);
    setStatusMsg(
      `Gmail sync: scanned ${res.emailsScanned} emails, updated ${res.applicationsUpdated} applications (${res.note}).`
    );
  };

  return (
    <form className="grid-2" encType="application/x-www-form-urlencoded" onSubmit={handleSave}>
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
        <h3 style={{ marginTop: 0 }}>App Notifications &amp; Email</h3>

        <label className="checkbox-row">
          <input
            type="checkbox"
            checked={form.desktopPushEnabled}
            onChange={(e) => setForm({ ...form, desktopPushEnabled: e.target.checked })}
          />
          Native App Push Notifications (directly from Opportunity Radar on Phone &amp; PC — no extra app needed)
        </label>

        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, marginBottom: 14 }}>
          <button type="button" className="btn btn-primary btn-sm" onClick={handleEnableAndTestAppPush}>
            <Smartphone size={14} /> Enable &amp; Test Phone/App Push
          </button>
          <button type="button" className="btn btn-sm" onClick={onTestDesktopPopup}>
            <Bell size={14} /> Test In-App Popup
          </button>
        </div>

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
          <label>Alert Email Address (where notifications are sent)</label>
          <input
            type="email"
            className="input"
            value={form.alertEmail}
            onChange={(e) => setForm({ ...form, alertEmail: e.target.value })}
            placeholder="your-email@gmail.com"
          />
        </div>

        <div className="field">
          <label>
            Gmail Address (sender &amp; inbox sync)
          </label>
          <input
            type="email"
            className="input"
            value={form.gmailEmail}
            onChange={(e) => setForm({ ...form, gmailEmail: e.target.value })}
            placeholder="your-email@gmail.com"
          />
        </div>

        <div className="field">
          <label>
            Gmail 16-char App Password {form.hasGmailAppPassword ? '(Saved ✓)' : '(for Local SMTP & Inbox Sync)'}
          </label>
          <input
            type="password"
            className="input"
            value={gmailAppPassword}
            onChange={(e) => setGmailAppPassword(e.target.value)}
            placeholder={form.hasGmailAppPassword ? '•••••••••••••••• (leave blank to keep)' : 'xxxx xxxx xxxx xxxx'}
          />
        </div>

        <div className="field">
          <label>
            Resend API Key {form.hasResendApiKey ? '(Saved ✓)' : '(Optional HTTPS Email for Render Free where port 587 is blocked)'}
          </label>
          <input
            type="password"
            className="input"
            value={resendApiKey}
            onChange={(e) => setResendApiKey(e.target.value)}
            placeholder={form.hasResendApiKey ? '•••••••••••••••• (leave blank to keep)' : 're_xxxxxxxxx from resend.com'}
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

        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, marginTop: 10 }}>
          <button type="submit" className="btn btn-primary" disabled={saving}>
            <Save size={14} /> {saving ? 'Saving...' : 'Save Settings'}
          </button>
          <button type="button" className="btn" onClick={handleTestEmail}>
            <Mail size={14} /> Test Email
          </button>
          <button type="button" className="btn" onClick={handleSyncGmail}>
            <RefreshCw size={14} /> Sync Gmail
          </button>
        </div>

        {statusMsg && (
          <p style={{ marginTop: 12, fontSize: '0.84rem', color: '#93c5fd', fontWeight: 500 }}>
            {statusMsg}
          </p>
        )}

        <details style={{ marginTop: 14, fontSize: '0.82rem', color: 'var(--muted)' }}>
          <summary style={{ cursor: 'pointer', color: '#cbd5e1', fontWeight: 500 }}>
            Optional External Channels (ntfy / Telegram)
          </summary>
          <div style={{ marginTop: 10 }}>
            <label className="checkbox-row">
              <input
                type="checkbox"
                checked={form.ntfyEnabled}
                onChange={(e) => setForm({ ...form, ntfyEnabled: e.target.checked })}
              />
              ntfy push alerts
            </label>
            <div className="field">
              <label>ntfy Topic Name</label>
              <input
                className="input"
                value={form.ntfyTopic || ''}
                onChange={(e) => setForm({ ...form, ntfyTopic: e.target.value })}
              />
            </div>
            <label className="checkbox-row">
              <input
                type="checkbox"
                checked={form.telegramEnabled}
                onChange={(e) => setForm({ ...form, telegramEnabled: e.target.checked })}
              />
              Telegram Bot push alerts
            </label>
            <div className="field">
              <label>Telegram Chat ID</label>
              <input
                className="input"
                value={form.telegramChatId || ''}
                onChange={(e) => setForm({ ...form, telegramChatId: e.target.value })}
              />
            </div>
            <div className="field">
              <label>Telegram Bot Token (for test)</label>
              <input
                type="password"
                className="input"
                value={telegramBotToken}
                onChange={(e) => setTelegramBotToken(e.target.value)}
              />
            </div>
            <div style={{ display: 'flex', gap: 8 }}>
              <button type="button" className="btn btn-sm" onClick={handleTestNtfy}>
                Test ntfy
              </button>
              <button type="button" className="btn btn-sm" onClick={handleTestTelegram}>
                <Send size={13} /> Test Telegram
              </button>
            </div>
          </div>
        </details>
      </div>
    </form>
  );
};
