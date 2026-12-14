package com.documentprocessor.service;

import com.documentprocessor.dto.DocumentClassificationResult;
import com.documentprocessor.entity.DocumentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DocumentClassificationServiceTest {

    private DocumentClassificationService classificationService;

    @BeforeEach
    void setUp() {
        classificationService = new DocumentClassificationService(0.70);
    }

    @Test
    void classifiesInvoiceWithMultipleIndicators() {
        String invoiceText = """
                TAX INVOICE
                Invoice Number: INV-2026-0412
                Invoice Date: 14-12-2026
                Bill To: Acme Logistics Pvt Ltd
                Ship To: Warehouse 4, Bengaluru
                Subtotal: 10000.00
                CGST 9%: 900.00
                SGST 9%: 900.00
                Total Amount: 11800.00
                Payment Due: 30-12-2026
                """;

        DocumentClassificationResult result = classificationService.classify(invoiceText);

        assertEquals(DocumentType.INVOICE, result.detectedDocumentType());
        assertTrue(result.classificationConfidence() >= 0.70 && result.classificationConfidence() <= 1.0);
        assertFalse(result.requiresManualReview());
        assertTrue(result.matchedIndicators().size() >= 5);
    }

    @Test
    void classifiesInvoiceWithGstAndTotalAmount() {
        String gstInvoiceText = """
                Tax Invoice
                Invoice Number: GST-8891
                GST: 18%
                Subtotal: 5000
                Total Amount: 5900
                Payment Due immediately
                """;

        DocumentClassificationResult result = classificationService.classify(gstInvoiceText);

        assertEquals(DocumentType.INVOICE, result.detectedDocumentType());
        assertTrue(result.classificationConfidence() >= 0.70);
        assertFalse(result.requiresManualReview());
        assertTrue(result.matchedIndicators().contains("gst/tax id"));
        assertTrue(result.matchedIndicators().contains("total amount"));
    }

    @Test
    void classifiesResumeWithProfileExperienceSkillsAndProjects() {
        String resumeText = """
                Aarav Sharma
                Professional Summary
                Backend Java engineer with 4 years of cloud experience.
                Work Experience
                Senior Software Engineer at CloudCorp (2022 - Present)
                Technical Skills
                Java 17, Spring Boot, PostgreSQL, AWS S3, SQS, Textract
                Projects
                Scalable Document Processing System using AWS
                Education
                B.Tech Computer Science Engineering
                Certifications
                AWS Certified Solutions Architect
                """;

        DocumentClassificationResult result = classificationService.classify(resumeText);

        assertEquals(DocumentType.RESUME, result.detectedDocumentType());
        assertTrue(result.classificationConfidence() >= 0.70 && result.classificationConfidence() <= 1.0);
        assertFalse(result.requiresManualReview());
        assertTrue(result.matchedIndicators().size() >= 4);
    }

    @Test
    void classifiesMarksheetWithAcademicIndicators() {
        String marksheetText = """
                STATE UNIVERSITY EXAMINATION BOARD
                STATEMENT OF MARKS
                Examination: B.Tech Semester VI Regular
                Register Number: 21CS1045
                Subject Code | Subject Name | Maximum Marks | Marks Obtained | Grade
                CS601 Distributed Systems 100 88 A
                CS602 Cloud Computing 100 92 S
                Total Marks: 460
                CGPA: 9.15
                """;

        DocumentClassificationResult result = classificationService.classify(marksheetText);

        assertEquals(DocumentType.MARKSHEET, result.detectedDocumentType());
        assertTrue(result.classificationConfidence() >= 0.70 && result.classificationConfidence() <= 1.0);
        assertFalse(result.requiresManualReview());
        assertTrue(result.matchedIndicators().size() >= 5);
    }

    @Test
    void returnsOtherAndManualReviewForEmptyRandomSingleWordInsufficientAndAmbiguousText() {
        // 1. Empty / blank / null
        for (String empty : new String[]{null, "", "    \n\t  "}) {
            DocumentClassificationResult res = classificationService.classify(empty);
            assertEquals(DocumentType.OTHER, res.detectedDocumentType());
            assertEquals(0.0, res.classificationConfidence());
            assertTrue(res.requiresManualReview());
        }

        // 2. Random prose without domain signals
        DocumentClassificationResult randomRes = classificationService.classify(
                "The quick brown fox jumps over the lazy dog near the quiet river yesterday morning.");
        assertEquals(DocumentType.OTHER, randomRes.detectedDocumentType());
        assertEquals(0.0, randomRes.classificationConfidence());
        assertTrue(randomRes.requiresManualReview());

        // 3. Single common indicator word must never trigger a category
        DocumentClassificationResult singleWord = classificationService.classify(
                "Education is important for every citizen on this date in total name.");
        assertEquals(DocumentType.OTHER, singleWord.detectedDocumentType());
        assertTrue(singleWord.classificationConfidence() < 0.70);
        assertTrue(singleWord.requiresManualReview());

        // 4. Insufficient indicators (below 0.70 threshold)
        DocumentClassificationResult belowThreshold = classificationService.classify(
                "Invoice Date: 12-12-2026 Subtotal: 450.00");
        assertEquals(DocumentType.OTHER, belowThreshold.detectedDocumentType());
        assertTrue(belowThreshold.classificationConfidence() < 0.70);
        assertTrue(belowThreshold.requiresManualReview());

        // 5. Ambiguous document mixing strong Invoice & Marksheet signals closely
        String ambiguousText = """
                Invoice Number: 1001 Invoice Date: 12-12-2026 Bill To: Student Total Amount: 5000
                Statement of Marks Register Number: 21CS001 Marks Obtained: 420 CGPA: 8.4
                """;
        DocumentClassificationResult ambiguousRes = classificationService.classify(ambiguousText);
        assertEquals(DocumentType.OTHER, ambiguousRes.detectedDocumentType());
        assertTrue(ambiguousRes.classificationConfidence() < 0.70);
        assertTrue(ambiguousRes.requiresManualReview());
        assertTrue(ambiguousRes.classificationReason().toLowerCase().contains("ambiguous"));
    }

    @Test
    void respectsConfiguredThreshold() {
        DocumentClassificationService strictClassifier = new DocumentClassificationService(0.95);
        String moderateInvoice = """
                Invoice Number: INV-77
                Invoice Date: 10-12-2026
                Bill To: Beta Corp
                Subtotal: 100
                """;

        DocumentClassificationResult result = strictClassifier.classify(moderateInvoice);
        assertEquals(DocumentType.OTHER, result.detectedDocumentType());
        assertTrue(result.requiresManualReview());
        assertTrue(result.classificationConfidence() >= 0.70 && result.classificationConfidence() < 0.95);
    }

    @Test
    void verifiesManualSelectionMatchesAndFlagsConflicts() {
        String invoiceText = """
                Tax Invoice
                Invoice Number: INV-501
                Invoice Date: 14-12-2026
                Bill To: Global Traders
                Subtotal: 2000
                Total Amount: 2360
                """;
        DocumentClassificationResult verified =
                classificationService.classifyForRequestedType(invoiceText, DocumentType.INVOICE);

        assertEquals(DocumentType.INVOICE, verified.detectedDocumentType());
        assertTrue(verified.classificationConfidence() >= 0.70);
        assertFalse(verified.requiresManualReview());

        String marksheetText = """
                Statement of Marks
                Examination: Semester IV
                Register Number: REG-908
                Subject Code Subject Name Marks Obtained Maximum Marks Total Marks CGPA 8.7
                """;
        DocumentClassificationResult conflict =
                classificationService.classifyForRequestedType(marksheetText, DocumentType.INVOICE);

        assertEquals(DocumentType.MARKSHEET, conflict.detectedDocumentType());
        assertTrue(conflict.classificationConfidence() >= 0.70);
        assertTrue(conflict.requiresManualReview());
        assertTrue(conflict.classificationReason().contains("conflicts"));
    }

    @Test
    void detectsStrongCompetingClassificationWhenRawScoresAre140And074() {
        String competingText = """
                Tax Invoice
                Invoice Number: INV-9001
                Invoice Date: 14-12-2026
                Bill To: Acme Corp
                Subtotal: 1000
                GST: 180
                Statement of Marks
                Subject Code: CS101
                Subject Name: Distributed Systems
                """;

        var rawScores = classificationService.scoreAllRaw(competingText);
        assertEquals(1.40, rawScores.get(DocumentType.INVOICE), 0.0001);
        assertEquals(0.74, rawScores.get(DocumentType.MARKSHEET), 0.0001);

        DocumentClassificationResult result = classificationService.classify(competingText);

        assertEquals(DocumentType.OTHER, result.detectedDocumentType());
        assertTrue(result.requiresManualReview());
        assertTrue(result.classificationConfidence() >= 0.0 && result.classificationConfidence() < 0.70);
        assertTrue(result.classificationReason().contains("Ambiguous"));
    }
}
