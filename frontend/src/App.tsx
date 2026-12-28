import { useCallback, useEffect, useState } from 'react';
import {
  Bell,
  BellRing,
  Briefcase,
  Building2,
  Download,
  ListChecks,
  Radar,
  RefreshCw,
  Settings as SettingsIcon,
} from 'lucide-react';
import { api } from './api';
import { ApplicationsView } from './components/ApplicationsView';
import { CompaniesView } from './components/CompaniesView';
import { JobFeedView } from './components/JobFeedView';
import { NotificationsView } from './components/NotificationsView';
import { SettingsView } from './components/SettingsView';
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

type Tab = 'jobs' | 'applications' | 'notifications' | 'companies' | 'settings';

export default function App() {
  const [tab, setTab] = useState<Tab>('jobs');
  const [jobsData, setJobsData] = useState<JobListResponse>({
    items: [],
    stats: { total: 0, newToday: 0, internships: 0, hrRoles: 0, matched: 0 },
  });
  const [applications, setApplications] = useState<TrackedApplication[]>([]);
  const [sources, setSources] = useState<MonitoredSource[]>([]);
  const [notifications, setNotifications] = useState<NotificationEvent[]>([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [settings, setSettings] = useState<RadarSettings | null>(null);
  const [refreshStatus, setRefreshStatus] = useState<RefreshStatus | null>(null);
  const [countdownText, setCountdownText] = useState('30m 00s');
  const [refreshing, setRefreshing] = useState(false);

  const [filterType, setFilterType] = useState('');
  const [filterSource, setFilterSource] = useState('');
  const [matchedOnly, setMatchedOnly] = useState(false);
  const [savedOnly, setSavedOnly] = useState(false);
  const [search, setSearch] = useState('');

  const [notifPerm, setNotifPerm] = useState<NotificationPermission>(
    typeof Notification !== 'undefined' ? Notification.permission : 'default'
  );
  const [installPrompt, setInstallPrompt] = useState<Event | null>(null);
  const [sharedLink, setSharedLink] = useState<{ title: string; url: string; description: string } | null>(() => {
    const params = new URLSearchParams(window.location.search);
    const shareUrl = params.get('share_url') || '';
    const shareText = params.get('share_text') || '';
    const shareTitle = params.get('share_title') || '';
    const extractedUrl = shareUrl || (shareText.match(/https?:\/\/\S+/)?.[0] ?? '');
    if (extractedUrl || shareTitle || shareText) {
      return { title: shareTitle, url: extractedUrl, description: shareText };
    }
    return null;
  });
  const [toasts, setToasts] = useState<Array<{ id: number; title: string; body: string }>>([]);

  useEffect(() => {
    const handler = (e: Event) => {
      e.preventDefault();
      setInstallPrompt(e);
    };
    window.addEventListener('beforeinstallprompt', handler);
    return () => window.removeEventListener('beforeinstallprompt', handler);
  }, []);

  const handleInstallApp = async () => {
    const promptEvt = installPrompt as Event & { prompt?: () => Promise<void> };
    if (promptEvt && promptEvt.prompt) {
      await promptEvt.prompt();
      setInstallPrompt(null);
    }
  };

  const pushToast = useCallback((title: string, body: string) => {
    const id = Date.now() + Math.random();
    setToasts((prev) => [{ id, title, body }, ...prev].slice(0, 4));
    setTimeout(() => {
      setToasts((prev) => prev.filter((t) => t.id !== id));
    }, 6000);
  }, []);

  const showDesktopPopup = useCallback(
    (title: string, body: string, url?: string | null) => {
      pushToast(title, body);
      if (typeof Notification === 'undefined' || Notification.permission !== 'granted') return;
      if ('serviceWorker' in navigator) {
        navigator.serviceWorker.ready
          .then((reg) =>
            reg.showNotification(title, {
              body,
              data: { url: url || '/' },
            })
          )
          .catch(() => {
            new Notification(title, { body });
          });
      } else {
        new Notification(title, { body });
      }
    },
    [pushToast]
  );

  const loadJobs = useCallback(async () => {
    const res = await api.getJobs({
      type: filterType || undefined,
      source: filterSource || undefined,
      status: savedOnly ? 'SAVED' : undefined,
      matchedOnly,
      q: search || undefined,
    });
    setJobsData(res);
  }, [filterType, filterSource, savedOnly, matchedOnly, search]);

  const loadAll = useCallback(async () => {
    const [apps, srcs, notifs, cfg, refStat] = await Promise.all([
      api.getApplications(),
      api.getSources(),
      api.getNotifications(),
      api.getSettings(),
      api.getRefreshStatus(),
    ]);
    setApplications(apps);
    setSources(srcs);
    setNotifications(notifs.items);
    setUnreadCount(notifs.unreadCount);
    setSettings(cfg);
    setRefreshStatus(refStat);
    setRefreshing(refStat.refreshing);
  }, []);

  useEffect(() => {
    loadAll().catch(() => {});
  }, [loadAll]);

  useEffect(() => {
    loadJobs().catch(() => {});
  }, [loadJobs]);

  // Live SSE subscription for instant 30-min refresh & new opening pop-ups
  useEffect(() => {
    const es = new EventSource('/api/events/stream');

    es.addEventListener('new_job', (ev) => {
      try {
        const data = JSON.parse((ev as MessageEvent).data) as NotificationEvent;
        showDesktopPopup(`New Opening: ${data.title}`, data.message, data.applyUrl);
        loadJobs().catch(() => {});
        api.getNotifications().then((n) => {
          setNotifications(n.items);
          setUnreadCount(n.unreadCount);
        });
      } catch {
        // ignore parse errors
      }
    });

    es.addEventListener('application_update', (ev) => {
      try {
        const data = JSON.parse((ev as MessageEvent).data) as NotificationEvent;
        showDesktopPopup(data.title, data.message, data.applyUrl);
        api.getApplications().then(setApplications).catch(() => {});
        api.getNotifications().then((n) => {
          setNotifications(n.items);
          setUnreadCount(n.unreadCount);
        });
      } catch {
        // ignore
      }
    });

    es.addEventListener('refresh_completed', () => {
      setRefreshing(false);
      loadJobs().catch(() => {});
      loadAll().catch(() => {});
    });

    return () => es.close();
  }, [loadAll, loadJobs, showDesktopPopup]);

  // Countdown timer to next 30-minute refresh
  useEffect(() => {
    const timer = setInterval(() => {
      if (!refreshStatus?.nextRefreshAt) return;
      const diffSec = Math.max(
        0,
        Math.floor((new Date(refreshStatus.nextRefreshAt).getTime() - Date.now()) / 1000)
      );
      const mins = Math.floor(diffSec / 60);
      const secs = diffSec % 60;
      setCountdownText(`${mins}m ${String(secs).padStart(2, '0')}s`);
    }, 1000);
    return () => clearInterval(timer);
  }, [refreshStatus?.nextRefreshAt]);

  // Live-poll feed and status every 6s while a discovery cycle is running (resilient if proxy buffers SSE)
  useEffect(() => {
    if (!refreshing) return;
    const poller = setInterval(() => {
      loadJobs().catch(() => {});
      api.getRefreshStatus().then((stat) => {
        setRefreshStatus(stat);
        setRefreshing(stat.refreshing);
      }).catch(() => {});
    }, 6000);
    return () => clearInterval(poller);
  }, [refreshing, loadJobs]);

  const handleRefreshNow = async () => {
    setRefreshing(true);
    try {
      await api.refreshNow();
      await Promise.all([loadJobs(), loadAll()]);
    } finally {
      setRefreshing(false);
    }
  };

  const subscribeToNativeWebPush = useCallback(async (): Promise<boolean> => {
    if (!('serviceWorker' in navigator) || !('PushManager' in window)) {
      return false;
    }
    try {
      const reg = await navigator.serviceWorker.ready;
      const { publicKey } = await api.getPushPublicKey();
      if (!publicKey) return false;
      let existing = await reg.pushManager.getSubscription();
      if (!existing) {
        const padding = '='.repeat((4 - (publicKey.length % 4)) % 4);
        const base64 = (publicKey + padding).replace(/-/g, '+').replace(/_/g, '/');
        const raw = window.atob(base64);
        const keyArray = new Uint8Array(raw.length);
        for (let i = 0; i < raw.length; i++) keyArray[i] = raw.charCodeAt(i);
        existing = await reg.pushManager.subscribe({
          userVisibleOnly: true,
          applicationServerKey: keyArray,
        });
      }
      await api.subscribePush(existing.toJSON());
      return true;
    } catch {
      return false;
    }
  }, []);

  // Re-sync existing browser push subscription cleanly on load if permission is already granted
  useEffect(() => {
    if (typeof Notification !== 'undefined' && Notification.permission === 'granted') {
      subscribeToNativeWebPush().catch(() => {});
    }
  }, [subscribeToNativeWebPush]);

  const requestDesktopNotifications = async () => {
    if (typeof Notification === 'undefined') return;
    const perm = await Notification.requestPermission();
    setNotifPerm(perm);
    if (perm === 'granted') {
      const subscribed = await subscribeToNativeWebPush();
      showDesktopPopup(
        'Opportunity Radar Alerts Enabled',
        subscribed
          ? 'This device is subscribed to direct Opportunity Radar push alerts (even when the app is closed).'
          : 'Browser notifications enabled.'
      );
    }
  };

  const handleJobStatus = async (id: number, status: JobStatus) => {
    await api.updateJobStatus(id, status);
    await loadJobs();
    if (status === 'APPLIED') {
      api.getApplications().then(setApplications).catch(() => {});
    }
  };

  return (
    <div className="app-shell">
      <header className="topbar">
        <div className="brand-group">
          <div className="brand-title">
            <span className="brand-logo">
              <Radar size={18} color="#fff" />
            </span>
            Opportunity Radar
          </div>
          <span className="live-pill">
            <span className="pulse-dot" />
            Live · {settings?.refreshIntervalMinutes ?? 30}m cycle
          </span>
          {settings && (settings.indiaOnly || settings.internAnd2027Only) && (
            <span className="tag tag-intern">
              {settings.indiaOnly ? 'India Only' : 'Global'} ·{' '}
              {settings.internAnd2027Only ? 'Interns & 2027 Passouts' : 'All Levels'}
            </span>
          )}
        </div>

        <div className="topbar-actions">
          <span className="refresh-meta">
            {refreshStatus?.lastRefreshedAt
              ? `Last: ${new Date(refreshStatus.lastRefreshedAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })} · `
              : ''}
            Next: {countdownText}
          </span>
          {installPrompt && (
            <button className="btn btn-install btn-sm" onClick={handleInstallApp}>
              <Download size={14} /> Install App
            </button>
          )}
          <button
            className="btn btn-sm"
            onClick={requestDesktopNotifications}
            title="Enable Browser / Mobile Notifications"
          >
            <BellRing size={14} />
            {notifPerm === 'granted' ? 'Alerts On' : 'Enable Alerts'}
          </button>
          <button
            className="btn btn-primary btn-sm"
            onClick={handleRefreshNow}
            disabled={refreshing}
          >
            <RefreshCw size={14} />
            {refreshing ? 'Refreshing...' : 'Refresh Now'}
          </button>
        </div>
      </header>

      <nav className="desktop-nav">
        <button
          className={`nav-tab ${tab === 'jobs' ? 'active' : ''}`}
          onClick={() => setTab('jobs')}
        >
          <Briefcase size={16} /> Job Listings
          <span className="badge-count">{jobsData.stats.total}</span>
        </button>
        <button
          className={`nav-tab ${tab === 'applications' ? 'active' : ''}`}
          onClick={() => setTab('applications')}
        >
          <ListChecks size={16} /> My Applications
          <span className="badge-count">{applications.length}</span>
        </button>
        <button
          className={`nav-tab ${tab === 'notifications' ? 'active' : ''}`}
          onClick={() => setTab('notifications')}
        >
          <Bell size={16} /> Notifications
          {unreadCount > 0 && (
            <span className="badge-count badge-alert">{unreadCount}</span>
          )}
        </button>
        <button
          className={`nav-tab ${tab === 'companies' ? 'active' : ''}`}
          onClick={() => setTab('companies')}
        >
          <Building2 size={16} /> Companies
          <span className="badge-count">{sources.length}</span>
        </button>
        <button
          className={`nav-tab ${tab === 'settings' ? 'active' : ''}`}
          onClick={() => setTab('settings')}
        >
          <SettingsIcon size={16} /> Settings
        </button>
      </nav>

      <main>
        {tab === 'jobs' && (
          <JobFeedView
            jobs={jobsData.items}
            stats={jobsData.stats}
            filterType={filterType}
            setFilterType={setFilterType}
            filterSource={filterSource}
            setFilterSource={setFilterSource}
            matchedOnly={matchedOnly}
            setMatchedOnly={setMatchedOnly}
            savedOnly={savedOnly}
            setSavedOnly={setSavedOnly}
            search={search}
            setSearch={setSearch}
            sharedLink={sharedLink}
            onClearSharedLink={() => {
              setSharedLink(null);
              if (window.location.search) {
                window.history.replaceState({}, '', window.location.pathname);
              }
            }}
            onStatusChange={handleJobStatus}
            onDeleteJob={async (id) => {
              try {
                await api.deleteJob(id);
                await loadJobs();
                api.getNotifications().then((n) => {
                  setNotifications(n.items);
                  setUnreadCount(n.unreadCount);
                }).catch(() => {});
              } catch (err) {
                pushToast(
                  'Could not delete listing',
                  err instanceof Error ? err.message : 'Please try again in a few seconds.'
                );
              }
            }}
            onManualAdd={async (payload) => {
              await api.addManualJob(payload);
              await loadJobs();
            }}
          />
        )}

        {tab === 'applications' && (
          <ApplicationsView
            applications={applications}
            onCreate={async (payload) => {
              await api.createApplication(payload);
              setApplications(await api.getApplications());
            }}
            onUpdateStatus={async (id, status: ApplicationStatus) => {
              await api.updateApplication(id, { status });
              setApplications(await api.getApplications());
            }}
            onDelete={async (id) => {
              await api.deleteApplication(id);
              setApplications(await api.getApplications());
            }}
          />
        )}

        {tab === 'notifications' && (
          <NotificationsView
            notifications={notifications}
            onMarkRead={async (id) => {
              await api.markNotificationRead(id);
              const n = await api.getNotifications();
              setNotifications(n.items);
              setUnreadCount(n.unreadCount);
            }}
            onMarkAllRead={async () => {
              await api.markAllNotificationsRead();
              const n = await api.getNotifications();
              setNotifications(n.items);
              setUnreadCount(n.unreadCount);
            }}
          />
        )}

        {tab === 'companies' && (
          <CompaniesView
            sources={sources}
            onCreate={async (payload) => {
              await api.createSource(payload);
              setSources(await api.getSources());
            }}
            onToggle={async (id, enabled) => {
              await api.toggleSource(id, enabled);
              setSources(await api.getSources());
            }}
            onDelete={async (id) => {
              await api.deleteSource(id);
              setSources(await api.getSources());
            }}
          />
        )}

        {tab === 'settings' && settings && (
          <SettingsView
            settings={settings}
            onSave={async (updated) => {
              setSettings(await api.updateSettings(updated));
              await loadJobs();
            }}
            onTestEmail={(payload) => api.testEmail(payload)}
            onEnableAppPush={async () => {
              if (typeof Notification === 'undefined') return false;
              const perm = await Notification.requestPermission();
              setNotifPerm(perm);
              if (perm !== 'granted') return false;
              return subscribeToNativeWebPush();
            }}
            onTestAppPush={() => api.testAppPush()}
            onTestNtfy={(serverUrl, topic) => api.testNtfy(serverUrl, topic)}
            onTestTelegram={(chatId, botToken) => api.testTelegram(chatId, botToken)}
            onSyncGmail={async (pwd) => {
              const res = await api.syncGmail(pwd);
              await loadAll();
              await loadJobs();
              return res;
            }}
            onTestDesktopPopup={() =>
              showDesktopPopup(
                'Opportunity Radar Test Alert',
                'Desktop pop-up alerts are working!'
              )
            }
          />
        )}
      </main>

      {toasts.length > 0 && (
        <div className="toast-stack">
          {toasts.map((t) => (
            <div key={t.id} className="toast">
              <strong>{t.title}</strong>
              <div style={{ color: 'var(--muted)', marginTop: 3 }}>{t.body}</div>
            </div>
          ))}
        </div>
      )}

      <nav className="mobile-bottom-nav" aria-label="Mobile Navigation">
        <button
          className={`mobile-nav-item ${tab === 'jobs' ? 'active' : ''}`}
          onClick={() => setTab('jobs')}
        >
          <Briefcase size={19} />
          <span>Jobs</span>
        </button>
        <button
          className={`mobile-nav-item ${tab === 'applications' ? 'active' : ''}`}
          onClick={() => setTab('applications')}
        >
          <ListChecks size={19} />
          <span>Applied</span>
        </button>
        <button
          className={`mobile-nav-item ${tab === 'notifications' ? 'active' : ''}`}
          onClick={() => setTab('notifications')}
        >
          <Bell size={19} />
          <span>Alerts</span>
          {unreadCount > 0 && (
            <span className="mobile-nav-badge">{unreadCount > 99 ? '99+' : unreadCount}</span>
          )}
        </button>
        <button
          className={`mobile-nav-item ${tab === 'companies' ? 'active' : ''}`}
          onClick={() => setTab('companies')}
        >
          <Building2 size={19} />
          <span>Companies</span>
        </button>
        <button
          className={`mobile-nav-item ${tab === 'settings' ? 'active' : ''}`}
          onClick={() => setTab('settings')}
        >
          <SettingsIcon size={19} />
          <span>Settings</span>
        </button>
      </nav>
    </div>
  );
}
