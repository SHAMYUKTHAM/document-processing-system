package com.documentprocessor.service.extraction;

import com.documentprocessor.dto.extraction.ExtractionResult;
import com.documentprocessor.entity.DocumentType;
import com.documentprocessor.entity.ExtractionStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MarksheetExtractorTest {

    private MarksheetExtractor extractor;

    @BeforeEach
    void setUp() {
        extractor = new MarksheetExtractor(new ExtractionValidationService(new ObjectMapper()));
    }

    @Test
    void extractsMultipleSubjectsAndCalculatesReliablePercentage() {
        String ocr = """
                National Engineering University
                STATEMENT OF MARKS
                Student Name: Ananya Rao
                Register Number: 21CS1045
                Examination: B.Tech Computer Science
                Semester: VI
                Academic Year: 2025-2026
                Subject Code Subject Name Internal External Total Max Grade Result
                CS601 Distributed Systems 25 65 90 100 A PASS
                CS602 Cloud Computing 24 66 90 100 A PASS
                CS603 Machine Learning 20 60 80 100 B PASS
                Total Marks: 260 / 300
                CGPA: 8.7
                Result: PASS
                """;

        ExtractionResult result = extractor.extract(ocr);

        assertEquals(DocumentType.MARKSHEET, result.documentType());
        assertEquals(ExtractionStatus.COMPLETED, result.extractionStatus());
        assertFalse(result.requiresManualReview());
        assertEquals("Ananya Rao", result.extractedData().get("studentName"));
        assertEquals("21CS1045", result.extractedData().get("registerNumber"));
        assertEquals("National Engineering University", result.extractedData().get("institutionName"));
        assertEquals("PASS", result.extractedData().get("result"));
        assertEquals(0, new java.math.BigDecimal("86.67").compareTo(
                new java.math.BigDecimal(String.valueOf(result.extractedData().get("percentage")))));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> subjects = (List<Map<String, Object>>) result.extractedData().get("subjects");
        assertEquals(3, subjects.size());
        assertEquals("CS601", subjects.get(0).get("subjectCode"));
        assertEquals("CS602", subjects.get(1).get("subjectCode"));
        assertEquals("CS603", subjects.get(2).get("subjectCode"));
    }

    @Test
    void handlesMissingSubjectMarksWithoutFabricatingScores() {
        String ocr = """
                City College University
                STATEMENT OF MARKS
                Student Name: Kiran Das
                Register Number: 21CS2099
                Examination: Semester IV
                CS401 Algorithms 82 100 A PASS
                CS402 Operating Systems AB
                Total Marks: 82
                """;

        ExtractionResult result = extractor.extract(ocr);

        assertEquals(ExtractionStatus.PARTIAL, result.extractionStatus());
        assertNull(result.extractedData().get("percentage"));
        assertTrue(result.validationWarnings().stream().anyMatch(w -> w.contains("Missing marks for subject")));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> subjects = (List<Map<String, Object>>) result.extractedData().get("subjects");
        assertEquals(2, subjects.size());
        assertNull(subjects.get(1).get("totalMarks"));
    }

    @Test
    void flagsInconsistentSubjectTotalsAndComponentMismatch() {
        String ocr = """
                State University
                STATEMENT OF MARKS
                Student Name: Meera Iyer
                Register Number: 22EC008
                Examination: Semester II
                EC201 Signals 20 50 75 100 B PASS
                EC202 Circuits 25 60 85 100 A PASS
                Total Marks: 200 / 200
                """;

        ExtractionResult result = extractor.extract(ocr);

        assertEquals(ExtractionStatus.NEEDS_REVIEW, result.extractionStatus());
        assertTrue(result.requiresManualReview());
        assertTrue(result.validationWarnings().stream().anyMatch(w -> w.contains("Internal + external marks mismatch")));
        assertTrue(result.validationWarnings().stream().anyMatch(w -> w.contains("Subject totals sum")));
    }

    @Test
    void rejectsSyllabusResemblingMarksheet() {
        String syllabus = """
                COURSE SYLLABUS
                Examination: End Semester Evaluation
                Course Objectives
                Understand distributed consensus algorithms.
                Module 1: Replication and Raft
                Module 2: Distributed Transactions
                Recommended Textbooks: Designing Data-Intensive Applications
                """;

        ExtractionResult result = extractor.extract(syllabus);

        assertEquals(ExtractionStatus.NEEDS_REVIEW, result.extractionStatus());
        assertTrue(result.requiresManualReview());
        assertTrue(((List<?>) result.extractedData().get("subjects")).isEmpty());
        assertTrue(result.validationWarnings().stream().anyMatch(w -> w.contains("Syllabus")));
    }
}
