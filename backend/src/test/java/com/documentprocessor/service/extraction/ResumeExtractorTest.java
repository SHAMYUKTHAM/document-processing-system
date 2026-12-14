package com.documentprocessor.service.extraction;

import com.documentprocessor.dto.extraction.ExtractionResult;
import com.documentprocessor.entity.DocumentType;
import com.documentprocessor.entity.ExtractionStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ResumeExtractorTest {

    private ResumeExtractor extractor;

    @BeforeEach
    void setUp() {
        extractor = new ResumeExtractor(new ExtractionValidationService(new ObjectMapper()));
    }

    @Test
    void extractsMultipleEducationWorkExperienceAndDeduplicatedSkills() {
        String ocr = """
                Priya Nair
                priya.nair@example.com
                9876543210
                Location: Bengaluru, India
                Professional Summary
                Full-stack software engineer specializing in distributed Java microservices and React apps.
                Technical Skills
                Java, Python, java, Spring Boot, React, PostgreSQL, Redis, Docker, react
                Work Experience
                Senior Software Engineer at CloudFlow Systems (2022 - Present)
                Built event-driven AWS pipelines processing 100k documents daily.
                Software Engineer at DataEdge Technologies (2020 - 2022)
                Developed REST APIs with Spring Boot and PostgreSQL.
                Education
                B.Tech in Computer Science | National Institute of Technology | 2016 - 2020 | CGPA: 8.9
                Diploma in Cloud Engineering | Tech University | 2020 - 2021 | 92.5%
                Certifications
                AWS Certified Solutions Architect
                Projects
                DocFlow Scalable File Processing Platform
                """;

        ExtractionResult result = extractor.extract(ocr);

        assertEquals(DocumentType.RESUME, result.documentType());
        assertEquals(ExtractionStatus.COMPLETED, result.extractionStatus());
        assertFalse(result.requiresManualReview());
        assertEquals("Priya Nair", result.extractedData().get("candidateName"));
        assertEquals("priya.nair@example.com", result.extractedData().get("email"));
        assertEquals("9876543210", result.extractedData().get("phone"));
        assertEquals("Bengaluru, India", result.extractedData().get("location"));

        @SuppressWarnings("unchecked")
        List<String> techSkills = (List<String>) result.extractedData().get("technicalSkills");
        assertTrue(techSkills.containsAll(List.of("Java", "Python", "Spring Boot", "React", "PostgreSQL")));
        // Deduplicated case-insensitively ("Java" once, "React" once)
        assertEquals(1, techSkills.stream().filter(s -> s.equalsIgnoreCase("java")).count());
        assertEquals(1, techSkills.stream().filter(s -> s.equalsIgnoreCase("react")).count());

        @SuppressWarnings("unchecked")
        List<String> languages = (List<String>) result.extractedData().get("programmingLanguages");
        assertTrue(languages.containsAll(List.of("Java", "Python")));

        @SuppressWarnings("unchecked")
        List<?> education = (List<?>) result.extractedData().get("education");
        assertEquals(2, education.size());

        @SuppressWarnings("unchecked")
        List<?> experience = (List<?>) result.extractedData().get("workExperience");
        assertEquals(2, experience.size());
    }

    @Test
    void handlesMissingEmailOrPhoneWithoutFabrication() {
        String missingPhoneOnlyEmail = """
                Rohan Verma
                rohan@example.org
                Technical Skills
                Java, Spring Boot, PostgreSQL
                Education
                B.Tech in Information Technology | State University | 2019 - 2023
                """;

        ExtractionResult partial = extractor.extract(missingPhoneOnlyEmail);
        assertEquals(ExtractionStatus.PARTIAL, partial.extractionStatus());
        assertEquals("rohan@example.org", partial.extractedData().get("email"));
        assertNull(partial.extractedData().get("phone"));
        assertTrue(partial.missingFields().contains("phone"));

        String missingBoth = """
                Rohan Verma
                Technical Skills
                Java, PostgreSQL
                Education
                B.Tech in Information Technology | State University | 2019 - 2023
                """;
        ExtractionResult needsReview = extractor.extract(missingBoth);
        assertEquals(ExtractionStatus.NEEDS_REVIEW, needsReview.extractionStatus());
        assertTrue(needsReview.requiresManualReview());
        assertTrue(needsReview.validationWarnings().stream().anyMatch(w -> w.contains("email and phone")));
    }

    @Test
    void rejectsJobDescriptionResemblingResume() {
        String jd = """
                Job Description
                CloudCorp Technologies Pvt Ltd
                Position Overview
                We are hiring a backend engineer.
                Responsibilities
                Design scalable microservices.
                Required Qualifications
                Education: B.Tech in Computer Science
                Technical Skills: Java, Spring Boot, AWS
                Work Experience: 3+ years
                Apply Now - Equal Opportunity Employer
                """;

        ExtractionResult result = extractor.extract(jd);

        assertEquals(ExtractionStatus.NEEDS_REVIEW, result.extractionStatus());
        assertTrue(result.requiresManualReview());
        assertNull(result.extractedData().get("candidateName"));
        assertTrue(result.validationWarnings().stream().anyMatch(w -> w.contains("Job Description")));
    }
}
