import type {
  ApplicationStatus,
  JobListResponse,
  JobStatus,
  MonitoredSource,
  NotificationEvent,
  RadarSettings,
  RefreshStatus,
  TrackedApplication,
} from './types';

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(path, {
    headers: { 'Content-Type': 'application/json', ...(init?.headers || {}) },
    ...init,
  });
  if (!res.ok) {
    const text = await res.text();
    throw new Error(text || `HTTP ${res.status}`);
  }
  if (res.status === 204) return undefined as T;
  return res.json() as Promise<T>;
}

export const api = {
  getJobs(params: {
    type?: string;
    source?: string;
    status?: string;
    matchedOnly?: boolean;
    q?: string;
  }): Promise<JobListResponse> {
    const sp = new URLSearchParams();
    if (params.type) sp.set('type', params.type);
    if (params.source) sp.set('source', params.source);
    if (params.status) sp.set('status', params.status);
    if (params.matchedOnly) sp.set('matchedOnly', 'true');
    if (params.q) sp.set('q', params.q);
    return request<JobListResponse>(`/api/jobs?${sp.toString()}`);
  },

  updateJobStatus(id: number, status: JobStatus) {
    return request(`/api/jobs/${id}/status`, {
      method: 'PATCH',
      body: JSON.stringify({ status }),
    });
  },

  deleteJob(id: number): Promise<void> {
    return request(`/api/jobs/${id}`, { method: 'DELETE' });
  },

  addManualJob(payload: {
    company: string;
    title: string;
    location: string;
    applyUrl: string;
    description?: string;
    eligibility?: string;
  }) {
    return request('/api/jobs/manual', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  getApplications(): Promise<TrackedApplication[]> {
    return request('/api/applications');
  },

  createApplication(payload: Partial<TrackedApplication>): Promise<TrackedApplication> {
    return request('/api/applications', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  updateApplication(
    id: number,
    payload: { status?: ApplicationStatus; notes?: string; lastUpdateNote?: string }
  ): Promise<TrackedApplication> {
    return request(`/api/applications/${id}`, {
      method: 'PATCH',
      body: JSON.stringify(payload),
    });
  },

  deleteApplication(id: number): Promise<void> {
    return request(`/api/applications/${id}`, { method: 'DELETE' });
  },

  getSources(): Promise<MonitoredSource[]> {
    return request('/api/sources');
  },

  createSource(payload: Partial<MonitoredSource>): Promise<MonitoredSource> {
    return request('/api/sources', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  toggleSource(id: number, enabled: boolean): Promise<MonitoredSource> {
    return request(`/api/sources/${id}`, {
      method: 'PATCH',
      body: JSON.stringify({ enabled }),
    });
  },

  deleteSource(id: number): Promise<void> {
    return request(`/api/sources/${id}`, { method: 'DELETE' });
  },

  getNotifications(): Promise<{ items: NotificationEvent[]; unreadCount: number }> {
    return request('/api/notifications');
  },

  markNotificationRead(id: number) {
    return request(`/api/notifications/${id}/read`, { method: 'PATCH' });
  },

  markAllNotificationsRead() {
    return request('/api/notifications/read-all', { method: 'POST' });
  },

  getSettings(): Promise<RadarSettings> {
    return request('/api/settings');
  },

  updateSettings(settings: RadarSettings): Promise<RadarSettings> {
    return request('/api/settings', {
      method: 'PUT',
      body: JSON.stringify(settings),
    });
  },

  testEmail(payload: {
    email: string;
    gmailEmail?: string;
    gmailAppPassword?: string;
    resendApiKey?: string;
  }): Promise<{ sent: boolean; recipient: string; error?: string }> {
    return request('/api/settings/test-email', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  getPushPublicKey(): Promise<{ publicKey: string; subscriberCount: number }> {
    return request('/api/push/public-key');
  },

  subscribePush(sub: PushSubscriptionJSON): Promise<{ subscribed: boolean; subscriberCount: number }> {
    return request('/api/push/subscribe', {
      method: 'POST',
      body: JSON.stringify(sub),
    });
  },

  testAppPush(): Promise<{ sentCount: number; subscriberCount: number }> {
    return request('/api/push/test', { method: 'POST' });
  },

  testNtfy(serverUrl: string, topic: string): Promise<{ sent: boolean; topic: string }> {
    return request('/api/settings/test-ntfy', {
      method: 'POST',
      body: JSON.stringify({ serverUrl, topic }),
    });
  },

  testTelegram(chatId: string, botToken?: string): Promise<{ sent: boolean; chatId: string }> {
    return request('/api/settings/test-telegram', {
      method: 'POST',
      body: JSON.stringify({ chatId, botToken: botToken || '' }),
    });
  },

  syncGmail(appPassword?: string): Promise<{
    emailsScanned: number;
    applicationsUpdated: number;
    note: string;
  }> {
    return request('/api/settings/sync-gmail', {
      method: 'POST',
      body: JSON.stringify({ appPassword: appPassword || '' }),
    });
  },

  getRefreshStatus(): Promise<RefreshStatus> {
    return request('/api/refresh/status');
  },

  refreshNow() {
    return request('/api/refresh', { method: 'POST' });
  },
};
