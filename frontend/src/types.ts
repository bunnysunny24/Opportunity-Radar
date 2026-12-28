export type JobType = 'INTERNSHIP' | 'NEW_GRAD' | 'FULL_TIME' | 'APPRENTICE' | 'HR';
export type WorkMode = 'REMOTE' | 'HYBRID' | 'ONSITE' | 'UNKNOWN';
export type JobStatus = 'NEW' | 'SAVED' | 'APPLIED' | 'HIDDEN' | 'EXPIRED' | 'DUPLICATE';
export type SourceType =
  | 'GREENHOUSE'
  | 'LEVER'
  | 'WORKDAY'
  | 'AMAZON_JOBS'
  | 'GOOGLE_CAREERS'
  | 'CAREER_PAGE'
  | 'RSS_FEED'
  | 'LINKEDIN_ALERT'
  | 'GMAIL_DIGEST'
  | 'THIRD_PARTY'
  | 'MANUAL';

export type ApplicationStatus =
  | 'INTERESTED'
  | 'SAVED'
  | 'APPLIED'
  | 'ASSESSMENT'
  | 'INTERVIEW'
  | 'UNDER_CONSIDERATION'
  | 'REJECTED'
  | 'OFFER'
  | 'WITHDRAWN';

export type FeedMode = 'ALL_NEWEST_FIRST' | 'MATCHED_FIRST' | 'MATCHED_ONLY';

export interface JobOpportunity {
  id: number;
  company: string;
  title: string;
  jobType: JobType;
  location: string;
  workMode: WorkMode;
  salary?: string | null;
  eligibility?: string | null;
  skills?: string | null;
  descriptionSnippet?: string | null;
  sourceType: SourceType;
  sourceName: string;
  applyUrl: string;
  postedAt?: string | null;
  discoveredAt: string;
  deadline?: string | null;
  matchScore: number;
  matchReasons?: string | null;
  relevantForUser: boolean;
  status: JobStatus;
}

export interface JobListResponse {
  items: JobOpportunity[];
  stats: {
    total: number;
    newToday: number;
    internships: number;
    hrRoles: number;
    matched: number;
  };
}

export interface TrackedApplication {
  id: number;
  jobOpportunityId?: number | null;
  company: string;
  roleTitle: string;
  location?: string | null;
  status: ApplicationStatus;
  source?: string | null;
  applyUrl?: string | null;
  appliedAt?: string | null;
  lastEmailAt?: string | null;
  lastUpdateNote?: string | null;
  notes?: string | null;
  updatedAt: string;
}

export interface MonitoredSource {
  id: number;
  companyName: string;
  category: string;
  connectorType: SourceType;
  endpointUrl: string;
  boardToken?: string | null;
  enabled: boolean;
  checkIntervalMinutes: number;
  lastCheckedAt?: string | null;
  lastStatus: string;
  lastError?: string | null;
  jobsFoundLastRun: number;
}

export interface NotificationEvent {
  id: number;
  type: 'NEW_JOB' | 'APPLICATION_UPDATE' | 'DEADLINE_REMINDER' | 'DIGEST' | 'SYSTEM';
  title: string;
  message: string;
  company?: string | null;
  jobId?: number | null;
  applyUrl?: string | null;
  channel: string;
  emailSent: boolean;
  readFlag: boolean;
  createdAt: string;
}

export interface RadarSettings {
  id: number;
  targetGraduationYear: number;
  refreshIntervalMinutes: number;
  feedMode: FeedMode;
  includeAllTechRoles: boolean;
  indiaOnly: boolean;
  internAnd2027Only: boolean;
  emailAlertsEnabled: boolean;
  desktopPushEnabled: boolean;
  dailyDigestEnabled: boolean;
  ntfyEnabled: boolean;
  ntfyServerUrl: string;
  ntfyTopic: string;
  telegramEnabled: boolean;
  telegramChatId: string;
  alertEmail: string;
  gmailImapEnabled: boolean;
  gmailEmail: string;
  gmailAppPassword?: string;
  resendApiKey?: string;
  hasGmailAppPassword?: boolean;
  hasResendApiKey?: boolean;
  preferredLocations: string;
  preferredRoles: string;
}

export interface RefreshStatus {
  refreshing: boolean;
  lastRefreshedAt: string;
  nextRefreshAt: string;
  recentRuns: Array<{
    id: number;
    triggerType: string;
    startedAt: string;
    finishedAt?: string;
    sourcesChecked: number;
    newJobsFound: number;
    duplicatesSkipped: number;
    status: string;
    summary?: string;
  }>;
}
