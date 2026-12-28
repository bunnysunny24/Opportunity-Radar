package com.bhavashesh.radar;

import com.bhavashesh.radar.connector.DiscoveredJob;
import com.bhavashesh.radar.model.*;
import com.bhavashesh.radar.service.JobMatchingService;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class JobMatchingServiceTest {

    private final JobMatchingService service = new JobMatchingService();

    @Test
    void deduplicatesUrlsWithDifferentTrackingParamsAndReqIds() {
        String key1 = service.computeDedupKey("Stripe", "Software Engineer, New Grad", "Bangalore",
                "https://boards.greenhouse.io/stripe/jobs/12345?utm_source=linkedin&gh_src=abc");
        String key2 = service.computeDedupKey("Stripe", "Software Engineer, New Grad", "Bangalore",
                "https://boards.greenhouse.io/stripe/jobs/12345/?ref=applynest");
        assertEquals(key1, key2);

        String wd1 = service.computeDedupKey("Airbus", "Retrofit Solutions Associate Engineer - Intern", "Bangalore Area",
                "https://ag.wd3.myworkdayjobs.com/Airbus/job/Bangalore-Area/Retrofit-Solutions-Associate-Engineer---Intern_JR10462015");
        String wd2 = service.computeDedupKey("Airbus", "Retrofit Solutions Associate Engineer - Intern", "Bangalore Area",
                "https://ag.wd3.myworkdayjobs.com/Airbus/job/Bangalore-Area/Retrofit-Solutions-Associate-Engineer---Intern_JR10462020");
        assertEquals(wd1, wd2);
    }

    @Test
    void classifiesAndScoresInternshipAndNewGradProperly() {
        RadarSettings settings = new RadarSettings();
        DiscoveredJob intern = new DiscoveredJob(
                "1", "Amazon", "SDE I Intern (Java / Distributed Systems)", "Bengaluru, India",
                null, null, null, "Build scalable Java and Spring Boot services.",
                SourceType.CAREER_PAGE, "Amazon Careers", "https://amazon.jobs/en/jobs/1",
                Instant.now(), null);

        JobOpportunity opp = service.toOpportunity(intern, settings);
        assertEquals(JobType.INTERNSHIP, opp.getJobType());
        assertTrue(opp.isRelevantForUser());
        assertTrue(opp.getMatchScore() >= 70);
        assertTrue(opp.getSkills().contains("Java"));
        assertTrue(service.passesScopeFilter(opp, settings));
    }

    @Test
    void penalizesSeniorRoles() {
        RadarSettings settings = new RadarSettings();
        DiscoveredJob senior = new DiscoveredJob(
                "2", "ExampleCorp", "Staff Principal Engineering Manager", "San Francisco, CA",
                null, null, null, "12+ years leading organizations",
                SourceType.GREENHOUSE, "ExampleCorp", "https://boards.greenhouse.io/ex/2",
                Instant.now(), null);

        JobOpportunity opp = service.toOpportunity(senior, settings);
        assertEquals(JobType.FULL_TIME, opp.getJobType());
        assertFalse(opp.isRelevantForUser());
        assertFalse(service.passesScopeFilter(opp, settings));
    }

    @Test
    void enforcesIndiaOnlyAndInternOr2027Scope() {
        RadarSettings settings = new RadarSettings();
        assertTrue(service.isIndiaLocation("Bengaluru, India"));
        assertTrue(service.isIndiaLocation("Hyderabad"));
        assertFalse(service.isIndiaLocation("Indianapolis, Indiana, US"));
        assertFalse(service.isIndiaLocation("San Francisco, CA"));

        JobOpportunity usIntern = service.toOpportunity(new DiscoveredJob(
                "3", "Stripe", "Software Engineer Intern", "San Francisco, US",
                null, null, null, "Summer 2027 internship",
                SourceType.GREENHOUSE, "Stripe", "https://boards.greenhouse.io/stripe/3",
                Instant.now(), null), settings);
        assertFalse(service.passesScopeFilter(usIntern, settings));

        JobOpportunity indiaSenior = service.toOpportunity(new DiscoveredJob(
                "4", "Stripe", "Senior Backend Engineer", "Bengaluru, India",
                null, null, null, "5+ years experience",
                SourceType.GREENHOUSE, "Stripe", "https://boards.greenhouse.io/stripe/4",
                Instant.now(), null), settings);
        assertFalse(service.passesScopeFilter(indiaSenior, settings));

        JobOpportunity india2027 = service.toOpportunity(new DiscoveredJob(
                "5", "Target", "Apprentice - Technology (2027 Batch)", "Bengaluru, India",
                null, null, null, "Open for 2027 passouts",
                SourceType.WORKDAY, "Target", "https://target.wd5.myworkdayjobs.com/5",
                Instant.now(), null), settings);
        assertTrue(service.passesScopeFilter(india2027, settings));

        JobOpportunity internalFalsePositive = service.toOpportunity(new DiscoveredJob(
                "6", "CrowdStrike", "Specialist 2, International Payroll", "India - Pune",
                null, null, null, "Payroll operations",
                SourceType.WORKDAY, "CrowdStrike", "https://crowdstrike.wd5.myworkdayjobs.com/6",
                Instant.now(), null), settings);
        assertEquals(JobType.FULL_TIME, internalFalsePositive.getJobType());
        assertFalse(service.passesScopeFilter(internalFalsePositive, settings));

        JobOpportunity batch2026Only = service.toOpportunity(new DiscoveredJob(
                "7", "NVIDIA", "AI ML Intern - Fall 2026", "Bengaluru, India",
                null, null, null, "For 2026 passouts only",
                SourceType.WORKDAY, "NVIDIA", "https://nvidia.wd5.myworkdayjobs.com/7",
                Instant.now(), null), settings);
        assertFalse(service.passesScopeFilter(batch2026Only, settings));

        // Full-JD check: title looks like generic apprentice, but bottom of JD says "from 2026 batch"
        JobOpportunity hidden2026BatchInJd = service.toOpportunity(new DiscoveredJob(
                "8", "Red Hat", "Apprentice - Associate Data Scientist", "Pune, India",
                null, null, null, "Join our 6-month apprenticeship program.",
                SourceType.WORKDAY, "Red Hat", "https://redhat.wd5.myworkdayjobs.com/8",
                Instant.now(), null,
                "About the Job: Join Pune team. ".repeat(30)
                        + " What You Will Bring: Bachelor's degree in engineering from 2026 batch."), settings);
        assertFalse(service.passesScopeFilter(hidden2026BatchInJd, settings));

        // Full-JD check: pursuing student without explicit 2027 year still allowed
        JobOpportunity pursuingStudent = service.toOpportunity(new DiscoveredJob(
                "9", "PayPal", "Software Engineering Intern", "Chennai, India",
                null, null, null, "Build backend services.",
                SourceType.WORKDAY, "PayPal", "https://paypal.wd1.myworkdayjobs.com/9",
                Instant.now(), null,
                "Requirements: Currently pursuing a Bachelor's degree in Computer Science."), settings);
        assertTrue(service.passesScopeFilter(pursuingStudent, settings));
        assertTrue(pursuingStudent.getEligibility().contains("Currently pursuing"));
    }

    @Test
    void classifiesHrRolesSeparatelyForIndiaHrTab() {
        RadarSettings settings = new RadarSettings();

        JobOpportunity hrIntern = service.toOpportunity(new DiscoveredJob(
                "10", "Stripe", "People Support Associate (Recruitment Coordination)", "Bengaluru, India",
                null, null, null, "Coordinate recruiting interviews and onboarding.",
                SourceType.GREENHOUSE, "Stripe (Greenhouse)", "https://boards.greenhouse.io/stripe/jobs/10",
                Instant.now(), null), settings);
        assertEquals(JobType.HR, hrIntern.getJobType());
        assertTrue(service.isCandidateTitle(hrIntern.getTitle()));
        assertTrue(service.passesScopeFilter(hrIntern, settings));
        assertFalse(hrIntern.isRelevantForUser());

        JobOpportunity assocRecruiter = service.toOpportunity(new DiscoveredJob(
                "11", "MongoDB", "Associate Recruiter", "Gurugram, India",
                null, null, null, "Talent acquisition and sourcing for campus recruiting.",
                SourceType.GREENHOUSE, "MongoDB (Greenhouse)", "https://boards.greenhouse.io/mongodb/jobs/11",
                Instant.now(), null), settings);
        assertEquals(JobType.HR, assocRecruiter.getJobType());
        assertTrue(service.passesScopeFilter(assocRecruiter, settings));
        assertTrue(assocRecruiter.getSkills().contains("Talent Acquisition"));

        JobOpportunity seniorHr = service.toOpportunity(new DiscoveredJob(
                "12", "MongoDB", "Senior Recruiter", "Gurugram, India",
                null, null, null, "5+ years recruiting experience.",
                SourceType.GREENHOUSE, "MongoDB (Greenhouse)", "https://boards.greenhouse.io/mongodb/jobs/12",
                Instant.now(), null), settings);
        assertFalse(service.isCandidateTitle(seniorHr.getTitle()));
        assertFalse(service.passesScopeFilter(seniorHr, settings));

        // Tech roles with recruiting org suffix (e.g. "Amazon University Talent Acquisition") must stay INTERNSHIP, not HR
        JobOpportunity amazonSde = service.toOpportunity(new DiscoveredJob(
                "13", "Amazon", "SDE I Intern, Amazon University Talent Acquisition", "Bengaluru, India",
                null, null, null, "Build Java distributed backend systems.",
                SourceType.AMAZON_JOBS, "Amazon Jobs", "https://www.amazon.jobs/en/jobs/10627794",
                Instant.now(), null), settings);
        assertEquals(JobType.INTERNSHIP, amazonSde.getJobType());
        assertTrue(amazonSde.isRelevantForUser());
    }
}
