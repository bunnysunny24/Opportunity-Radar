# Opportunity Radar — Personal Job & Internship Intelligence Platform

A real-time, job-feed-first personal opportunity discovery and application tracking platform built with **Java 17 + Spring Boot**, **React + TypeScript**, **PostgreSQL / H2**, **Gmail IMAP/SMTP integration**, and **Windows/Browser Push Notifications**.

## Features

1. **Job-Listings-First Experience**: Opens directly to your newest-first feed of discovered internships and graduate roles—zero clutter before the opportunities.
2. **30-Minute Automatic Refresh Cycle**: Continuously polls monitored company portals and ATS boards every 30 minutes (plus a manual **Refresh Now** button and live countdown).
3. **Real Multi-Source Discovery Connectors**:
   - **Greenhouse** public job board API (`boards-api.greenhouse.io`)
   - **Lever** public postings API (`api.lever.co`)
   - **Workday** CXS job search API (`myworkdayjobs.com`)
   - **Company Career Pages / RSS / Schema.org JSON-LD** parser
   - **Gmail IMAP Integration**: Parses job alert digests (LinkedIn Job Alerts, ApplyNest, Unstop, Wellfound, Internshala) and recruitment/application status emails (confirmations, assessments, interviews, under consideration, rejections, offers).
4. **Deduplication & Eligibility Scoring**: Normalizes URLs and hashes job signatures so previously discovered jobs are never re-alerted as new, while scoring 2027 B.Tech CSE / SDE / Backend / Java / AI-ML / Data / Apprentice relevance.
5. **Real-Time Notifications**:
   - **Live Browser & Windows Desktop Notifications** via Server-Sent Events (SSE) + Web Notification API / Service Worker
   - **Email Alerts** for genuinely new matching openings + **Daily Consolidated Digest**
6. **My Applications Tracker**: Separate pipeline for every job you applied to (`Interested`, `Saved`, `Applied`, `Assessment`, `Interview`, `Under Consideration`, `Offer`, `Rejected`) with automatic Gmail status updates.

## Quick Start (Local Development)

### Prerequisites
- Java 17+
- Node.js 20+ and npm
- Optional: PostgreSQL 16 (defaults to persistent local H2 file DB `./data/radar` with zero setup)

### 1. Configure Environment (Optional for Gmail & Email Alerts)
Copy `.env.example` to `.env` or set environment variables:
```powershell
Copy-Item .env.example .env
```
To enable Gmail reading & email alerts, generate a Google **App Password** (recommended for personal Gmail) and set `RADAR_GMAIL_EMAIL` and `RADAR_GMAIL_APP_PASSWORD`.

### 2. Run Backend (Port 8080)
```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

### 3. Run Frontend (Port 5173)
```powershell
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173` and click **Enable Desktop Alerts** + **Refresh Now**.

## Docker Compose (PostgreSQL + Backend + Frontend)
```powershell
docker compose up --build
```
Then open `http://localhost:3000`.
