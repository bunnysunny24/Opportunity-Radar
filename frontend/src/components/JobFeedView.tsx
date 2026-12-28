import React, { useState } from 'react';
import {
  Bookmark,
  CheckCircle2,
  ExternalLink,
  Flag,
  MapPin,
  Plus,
  Search,
  Sparkles,
  Trash2,
} from 'lucide-react';
import type { JobOpportunity, JobStatus } from '../types';

interface Props {
  jobs: JobOpportunity[];
  stats: { total: number; newToday: number; internships: number; hrRoles?: number; matched: number };
  filterType: string;
  setFilterType: (v: string) => void;
  filterSource: string;
  setFilterSource: (v: string) => void;
  matchedOnly: boolean;
  setMatchedOnly: (v: boolean) => void;
  savedOnly: boolean;
  setSavedOnly: (v: boolean) => void;
  search: string;
  setSearch: (v: string) => void;
  sharedLink?: { title: string; url: string; description: string } | null;
  onClearSharedLink?: () => void;
  onStatusChange: (id: number, status: JobStatus) => void;
  onDeleteJob: (id: number) => void;
  onManualAdd: (payload: {
    company: string;
    title: string;
    location: string;
    applyUrl: string;
    description?: string;
    eligibility?: string;
  }) => Promise<void>;
}

export const JobFeedView: React.FC<Props> = ({
  jobs,
  stats,
  filterType,
  setFilterType,
  filterSource,
  setFilterSource,
  matchedOnly,
  setMatchedOnly,
  savedOnly,
  setSavedOnly,
  search,
  setSearch,
  sharedLink,
  onClearSharedLink,
  onStatusChange,
  onDeleteJob,
  onManualAdd,
}) => {
  const [showAddModal, setShowAddModal] = useState(Boolean(sharedLink));
  const [company, setCompany] = useState('');
  const [title, setTitle] = useState(sharedLink?.title || '');
  const [location, setLocation] = useState('India / Remote');
  const [applyUrl, setApplyUrl] = useState(sharedLink?.url || '');
  const [eligibility, setEligibility] = useState('2027 Batch');
  const [description, setDescription] = useState(sharedLink?.description || '');
  const [submitting, setSubmitting] = useState(false);

  React.useEffect(() => {
    if (sharedLink) {
      setTitle(sharedLink.title || '');
      setApplyUrl(sharedLink.url || '');
      setDescription(sharedLink.description || '');
      setShowAddModal(true);
    }
  }, [sharedLink]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!company.trim() || !title.trim() || !applyUrl.trim()) return;
    setSubmitting(true);
    try {
      await onManualAdd({ company, title, location, applyUrl, eligibility, description });
      setCompany('');
      setTitle('');
      setApplyUrl('');
      setDescription('');
      setShowAddModal(false);
      onClearSharedLink?.();
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div>
      <div className="stat-strip">
        <div className="stat-chip">
          <strong>{stats.total}</strong>
          <span>India 2027 Feed</span>
        </div>
        <div className="stat-chip">
          <strong style={{ color: '#6ee7b7' }}>{stats.newToday}</strong>
          <span>New in 24h</span>
        </div>
        <div className="stat-chip">
          <strong style={{ color: '#93c5fd' }}>{stats.internships}</strong>
          <span>Internships</span>
        </div>
        <div className="stat-chip">
          <strong style={{ color: '#f9a8d4' }}>{stats.hrRoles ?? 0}</strong>
          <span>HR Roles</span>
        </div>
        <div className="stat-chip">
          <strong style={{ color: '#c4b5fd' }}>{stats.matched}</strong>
          <span>Best Matches</span>
        </div>
      </div>

      <div className="filter-bar">
        <div className="filter-pills">
          <button
            className={`pill ${!filterType && !matchedOnly && !savedOnly ? 'active' : ''}`}
            onClick={() => {
              setFilterType('');
              setMatchedOnly(false);
              setSavedOnly(false);
            }}
          >
            All ({stats.total})
          </button>
          <button
            className={`pill ${filterType === 'INTERNSHIP' ? 'active' : ''}`}
            onClick={() => {
              setFilterType(filterType === 'INTERNSHIP' ? '' : 'INTERNSHIP');
              setMatchedOnly(false);
              setSavedOnly(false);
            }}
          >
            Internships ({stats.internships})
          </button>
          <button
            className={`pill ${filterType === 'NEW_GRAD' ? 'active' : ''}`}
            onClick={() => {
              setFilterType(filterType === 'NEW_GRAD' ? '' : 'NEW_GRAD');
              setMatchedOnly(false);
              setSavedOnly(false);
            }}
          >
            New Grad
          </button>
          <button
            className={`pill ${filterType === 'APPRENTICE' ? 'active' : ''}`}
            onClick={() => {
              setFilterType(filterType === 'APPRENTICE' ? '' : 'APPRENTICE');
              setMatchedOnly(false);
              setSavedOnly(false);
            }}
          >
            Apprentice
          </button>
          <button
            className={`pill ${filterType === 'HR' ? 'active' : ''}`}
            onClick={() => {
              setFilterType(filterType === 'HR' ? '' : 'HR');
              setMatchedOnly(false);
              setSavedOnly(false);
            }}
          >
            HR Roles ({stats.hrRoles ?? 0})
          </button>
          <button
            className={`pill ${matchedOnly ? 'active' : ''}`}
            onClick={() => {
              setMatchedOnly(!matchedOnly);
              setFilterType('');
              setSavedOnly(false);
            }}
          >
            2027 Best Matches ({stats.matched})
          </button>
          <button
            className={`pill ${savedOnly ? 'active' : ''}`}
            onClick={() => {
              setSavedOnly(!savedOnly);
              setFilterType('');
              setMatchedOnly(false);
            }}
          >
            Saved
          </button>
        </div>

        <div className="search-controls">
          <div style={{ position: 'relative', flex: 1 }}>
            <Search
              size={14}
              style={{ position: 'absolute', left: 10, top: 11, color: 'var(--muted)' }}
            />
            <input
              className="input"
              style={{ paddingLeft: 30 }}
              placeholder="Search company, role, skill, city..."
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>
          <select
            className="select"
            style={{ width: 150 }}
            value={filterSource}
            onChange={(e) => setFilterSource(e.target.value)}
          >
            <option value="">All Sources</option>
            <option value="GREENHOUSE">Greenhouse</option>
            <option value="LEVER">Lever</option>
            <option value="WORKDAY">Workday</option>
            <option value="AMAZON_JOBS">Amazon Jobs</option>
            <option value="GOOGLE_CAREERS">Google Careers</option>
            <option value="CAREER_PAGE">Career Pages</option>
            <option value="LINKEDIN_ALERT">LinkedIn Alerts</option>
            <option value="GMAIL_DIGEST">Gmail Digests</option>
            <option value="MANUAL">Manual / Posts</option>
          </select>
          <button className="btn btn-sm" onClick={() => setShowAddModal(true)}>
            <Plus size={14} /> Add Link
          </button>
        </div>
      </div>

      {jobs.length === 0 ? (
        <div className="empty-state">
          <p style={{ margin: '0 0 8px', fontWeight: 600, color: '#e2e8f0' }}>
            No job listings match your current filter yet.
          </p>
          <p style={{ margin: 0, fontSize: '0.85rem' }}>
            Click <strong>Refresh Now</strong> in the top bar to fetch live openings from monitored
            companies (or add a direct job/LinkedIn post via <strong>Add Link</strong>).
          </p>
        </div>
      ) : (
        <div className="feed-list">
          {jobs.map((job) => (
            <article key={job.id} className="job-card">
              <div className="job-card-top">
                <div>
                  <div className="job-company-row">
                    <span className="company-avatar">
                      {job.company.charAt(0).toUpperCase()}
                    </span>
                    <span className="company-name">{job.company}</span>
                    <span
                      className={`tag ${
                        job.jobType === 'INTERNSHIP'
                          ? 'tag-intern'
                          : job.jobType === 'NEW_GRAD' || job.jobType === 'APPRENTICE'
                          ? 'tag-grad'
                          : job.jobType === 'HR'
                          ? 'tag-hr'
                          : ''
                      }`}
                    >
                      {job.jobType === 'HR' ? 'HR ROLE' : job.jobType.replace('_', ' ')}
                    </span>
                    {job.relevantForUser && (
                      <span className="tag tag-match" title={job.matchReasons || ''}>
                        <Sparkles size={11} style={{ marginRight: 4 }} />
                        {job.matchScore}% match
                      </span>
                    )}
                    <span className="tag">{job.sourceName}</span>
                    {job.status === 'APPLIED' && (
                      <span className="tag tag-intern">Applied</span>
                    )}
                    {job.status === 'SAVED' && <span className="tag">Saved</span>}
                  </div>
                  <h3 className="job-title">{job.title}</h3>
                </div>
                <div style={{ fontSize: '0.76rem', color: 'var(--muted)', textAlign: 'right' }}>
                  <div>Discovered {formatRelative(job.discoveredAt)}</div>
                  {job.postedAt && <div>Posted {formatDate(job.postedAt)}</div>}
                </div>
              </div>

              <div className="job-meta-row">
                <span style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                  <MapPin size={13} /> {job.location}
                  {job.workMode !== 'UNKNOWN' ? ` (${job.workMode})` : ''}
                </span>
                {job.salary && <span>Comp: {job.salary}</span>}
                {job.eligibility && <span>Eligibility: {job.eligibility}</span>}
                {job.deadline && <span>Deadline: {formatDate(job.deadline)}</span>}
              </div>

              {job.skills && (
                <div style={{ display: 'flex', flexWrap: 'wrap', gap: 5 }}>
                  {job.skills.split(',').map((s) => (
                    <span key={s.trim()} className="tag">
                      {s.trim()}
                    </span>
                  ))}
                </div>
              )}

              {job.descriptionSnippet && (
                <p className="job-snippet">{job.descriptionSnippet}</p>
              )}

              <div className="job-actions">
                <div className="action-group">
                  <a
                    href={job.applyUrl}
                    target="_blank"
                    rel="noreferrer"
                    className="btn btn-primary btn-sm"
                  >
                    Apply Directly <ExternalLink size={13} />
                  </a>
                  <button
                    className="btn btn-sm"
                    onClick={() =>
                      onStatusChange(job.id, job.status === 'SAVED' ? 'NEW' : 'SAVED')
                    }
                  >
                    <Bookmark size={13} /> {job.status === 'SAVED' ? 'Unsave' : 'Save'}
                  </button>
                  <button
                    className="btn btn-sm"
                    onClick={() => onStatusChange(job.id, 'APPLIED')}
                    disabled={job.status === 'APPLIED'}
                  >
                    <CheckCircle2 size={13} />{' '}
                    {job.status === 'APPLIED' ? 'Applied' : 'Mark Applied'}
                  </button>
                </div>

                <div className="action-group">
                  <button
                    className="btn btn-sm"
                    style={{ color: '#fca5a5', borderColor: 'rgba(239, 68, 68, 0.35)' }}
                    title="Delete role permanently (won't reappear on refresh)"
                    onClick={() => onDeleteJob(job.id)}
                  >
                    <Trash2 size={13} /> Delete
                  </button>
                  <button
                    className="btn btn-sm"
                    title="Mark duplicate or expired"
                    onClick={() => onStatusChange(job.id, 'DUPLICATE')}
                  >
                    <Flag size={13} /> Duplicate/Expired
                  </button>
                </div>
              </div>
            </article>
          ))}
        </div>
      )}

      {showAddModal && (
        <div className="modal-backdrop" onClick={() => setShowAddModal(false)}>
          <div className="modal-card" onClick={(e) => e.stopPropagation()}>
            <h3 style={{ marginTop: 0 }}>Add Job / LinkedIn Hiring Post</h3>
            <form encType="application/x-www-form-urlencoded" onSubmit={handleSubmit}>
              <div className="field">
                <label>Company *</label>
                <input
                  className="input"
                  value={company}
                  onChange={(e) => setCompany(e.target.value)}
                  required
                  placeholder="e.g., Juspay, Stripe, Amazon"
                />
              </div>
              <div className="field">
                <label>Role Title *</label>
                <input
                  className="input"
                  value={title}
                  onChange={(e) => setTitle(e.target.value)}
                  required
                  placeholder="e.g., Backend Engineer Intern (Java/Spring Boot)"
                />
              </div>
              <div className="field">
                <label>Location</label>
                <input
                  className="input"
                  value={location}
                  onChange={(e) => setLocation(e.target.value)}
                />
              </div>
              <div className="field">
                <label>Direct Apply / Post URL *</label>
                <input
                  className="input"
                  type="url"
                  value={applyUrl}
                  onChange={(e) => setApplyUrl(e.target.value)}
                  required
                  placeholder="https://..."
                />
              </div>
              <div className="field">
                <label>Eligibility</label>
                <input
                  className="input"
                  value={eligibility}
                  onChange={(e) => setEligibility(e.target.value)}
                />
              </div>
              <div className="field">
                <label>Notes / Description</label>
                <textarea
                  className="textarea"
                  rows={2}
                  value={description}
                  onChange={(e) => setDescription(e.target.value)}
                />
              </div>
              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 8 }}>
                <button
                  type="button"
                  className="btn"
                  onClick={() => setShowAddModal(false)}
                >
                  Cancel
                </button>
                <button type="submit" className="btn btn-primary" disabled={submitting}>
                  {submitting ? 'Saving...' : 'Add to Feed'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};

function formatDate(iso: string): string {
  try {
    return new Date(iso).toLocaleDateString(undefined, {
      month: 'short',
      day: 'numeric',
    });
  } catch {
    return iso;
  }
}

function formatRelative(iso: string): string {
  const diffMin = Math.max(0, Math.round((Date.now() - new Date(iso).getTime()) / 60000));
  if (diffMin < 1) return 'just now';
  if (diffMin < 60) return `${diffMin}m ago`;
  const hrs = Math.round(diffMin / 60);
  if (hrs < 24) return `${hrs}h ago`;
  return `${Math.round(hrs / 24)}d ago`;
}
