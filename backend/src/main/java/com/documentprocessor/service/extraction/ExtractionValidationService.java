package com.documentprocessor.service.extraction;

import com.documentprocessor.dto.extraction.ExtractionResult;
import com.documentprocessor.dto.extraction.InvoiceData;
import com.documentprocessor.dto.extraction.InvoiceLineItem;
import com.documentprocessor.dto.extraction.MarksheetData;
import com.documentprocessor.dto.extraction.MarksheetSubject;
import com.documentprocessor.dto.extraction.ResumeData;
import com.documentprocessor.entity.DocumentType;
import com.documentprocessor.entity.ExtractionStatus;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Validates extracted structured fields across Invoice, Resume, and Marksheet schemas
 * and computes missingFields, validationWarnings, requiresManualReview, and ExtractionStatus.
 */
@Service
public class ExtractionValidationService {

    private static final BigDecimal AMOUNT_TOLERANCE = new BigDecimal("0.05");
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final ObjectMapper objectMapper;

    public ExtractionValidationService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ExtractionResult finalizeInvoiceExtraction(InvoiceData data,
                                                      List<String> extractorWarnings,
                                                      boolean lookalikeRejected) {
        Set<String> warnings = new LinkedHashSet<>(extractorWarnings);
        List<String> extractedFields = new ArrayList<>();
        List<String> missingFields = new ArrayList<>();

        trackField(data.invoiceNumber() != null, "invoiceNumber", extractedFields, missingFields);
        trackField(data.invoiceDate() != null, "invoiceDate", extractedFields, missingFields);
        trackOptionalField(data.dueDate() != null, "dueDate", extractedFields);
        trackField(data.vendorName() != null, "vendorName", extractedFields, missingFields);
        trackOptionalField(data.vendorAddress() != null, "vendorAddress", extractedFields);
        trackOptionalField(data.vendorTaxId() != null, "vendorTaxId", extractedFields);
        trackOptionalField(data.customerName() != null, "customerName", extractedFields);
        trackOptionalField(data.customerAddress() != null, "customerAddress", extractedFields);
        trackField(data.currency() != null, "currency", extractedFields, missingFields);
        trackOptionalField(data.subtotal() != null, "subtotal", extractedFields);
        trackOptionalField(data.taxAmount() != null, "taxAmount", extractedFields);
        trackField(data.totalAmount() != null, "totalAmount", extractedFields, missingFields);
        trackOptionalField(data.paymentTerms() != null, "paymentTerms", extractedFields);
        if (!data.lineItems().isEmpty()) {
            extractedFields.add("lineItems");
        }

        boolean needsReview = lookalikeRejected;

        if (data.totalAmount() != null && data.totalAmount().compareTo(BigDecimal.ZERO) <= 0) {
            warnings.add("Invoice totalAmount must be greater than zero");
            needsReview = true;
        }
        if (data.subtotal() != null && data.subtotal().compareTo(BigDecimal.ZERO) < 0) {
            warnings.add("Invoice subtotal cannot be negative");
            needsReview = true;
        }
        if (data.taxAmount() != null && data.taxAmount().compareTo(BigDecimal.ZERO) < 0) {
            warnings.add("Invoice taxAmount cannot be negative");
            needsReview = true;
        }

        if (data.subtotal() != null && data.taxAmount() != null && data.totalAmount() != null) {
            BigDecimal expectedTotal = data.subtotal().add(data.taxAmount());
            BigDecimal diff = expectedTotal.subtract(data.totalAmount()).abs();
            if (diff.compareTo(AMOUNT_TOLERANCE) > 0) {
                warnings.add("Invoice arithmetic mismatch: subtotal (" + data.subtotal()
                        + ") + tax (" + data.taxAmount() + ") != totalAmount (" + data.totalAmount() + ")");
                needsReview = true;
            }
        }

        if (data.totalAmount() == null) {
            warnings.add("Invoice totalAmount could not be confidently identified");
            needsReview = true;
        }

        if (!data.lineItems().isEmpty() && data.subtotal() != null) {
            BigDecimal lineSum = BigDecimal.ZERO;
            boolean allLineAmountsPresent = true;
            for (InvoiceLineItem item : data.lineItems()) {
                if (item.amount() == null) {
                    allLineAmountsPresent = false;
                    break;
                }
                lineSum = lineSum.add(item.amount());
            }
            if (allLineAmountsPresent && lineSum.subtract(data.subtotal()).abs().compareTo(AMOUNT_TOLERANCE) > 0) {
                warnings.add("Line items sum (" + lineSum + ") differs from subtotal (" + data.subtotal() + ")");
                needsReview = true;
            }
        }

        ExtractionStatus status = resolveStatus(needsReview, missingFields, extractedFields);
        Map<String, Object> dataMap = toMap(data);

        return new ExtractionResult(
                "1.0",
                DocumentType.INVOICE,
                status,
                dataMap,
                extractedFields,
                missingFields,
                List.copyOf(warnings),
                needsReview || status == ExtractionStatus.NEEDS_REVIEW
        );
    }

    public ExtractionResult finalizeResumeExtraction(ResumeData data,
                                                     List<String> extractorWarnings,
                                                     boolean lookalikeRejected) {
        Set<String> warnings = new LinkedHashSet<>(extractorWarnings);
        List<String> extractedFields = new ArrayList<>();
        List<String> missingFields = new ArrayList<>();

        trackField(data.candidateName() != null, "candidateName", extractedFields, missingFields);
        trackField(data.email() != null, "email", extractedFields, missingFields);
        trackField(data.phone() != null, "phone", extractedFields, missingFields);
        trackOptionalField(data.location() != null, "location", extractedFields);
        trackOptionalField(data.professionalSummary() != null, "professionalSummary", extractedFields);

        boolean hasAnySkill = !data.technicalSkills().isEmpty()
                || !data.programmingLanguages().isEmpty()
                || !data.frameworks().isEmpty()
                || !data.databases().isEmpty();
        trackField(hasAnySkill, "technicalSkills", extractedFields, missingFields);
        trackField(!data.education().isEmpty(), "education", extractedFields, missingFields);
        trackOptionalField(!data.workExperience().isEmpty(), "workExperience", extractedFields);
        trackOptionalField(!data.certifications().isEmpty(), "certifications", extractedFields);
        trackOptionalField(!data.projects().isEmpty(), "projects", extractedFields);

        boolean needsReview = lookalikeRejected;
        if (data.email() == null && data.phone() == null && !lookalikeRejected) {
            warnings.add("Both email and phone contact details are missing from resume");
            needsReview = true;
        }
        if (data.candidateName() == null && !lookalikeRejected) {
            warnings.add("Candidate name could not be reliably identified");
        }

        ExtractionStatus status = resolveStatus(needsReview, missingFields, extractedFields);
        return new ExtractionResult(
                "1.0",
                DocumentType.RESUME,
                status,
                toMap(data),
                extractedFields,
                missingFields,
                List.copyOf(warnings),
                needsReview || status == ExtractionStatus.NEEDS_REVIEW
        );
    }

    public ExtractionResult finalizeMarksheetExtraction(MarksheetData data,
                                                        List<String> extractorWarnings,
                                                        boolean lookalikeRejected) {
        Set<String> warnings = new LinkedHashSet<>(extractorWarnings);
        List<String> extractedFields = new ArrayList<>();
        List<String> missingFields = new ArrayList<>();

        trackField(data.studentName() != null, "studentName", extractedFields, missingFields);
        trackField(data.registerNumber() != null, "registerNumber", extractedFields, missingFields);
        trackOptionalField(data.institutionName() != null, "institutionName", extractedFields);
        trackField(data.examinationName() != null, "examinationName", extractedFields, missingFields);
        trackOptionalField(data.academicYear() != null, "academicYear", extractedFields);
        trackOptionalField(data.semester() != null, "semester", extractedFields);
        trackField(!data.subjects().isEmpty(), "subjects", extractedFields, missingFields);
        trackField(data.totalMarks() != null, "totalMarks", extractedFields, missingFields);
        trackOptionalField(data.maximumMarks() != null, "maximumMarks", extractedFields);
        trackOptionalField(data.percentage() != null, "percentage", extractedFields);
        trackOptionalField(data.grade() != null, "grade", extractedFields);
        trackOptionalField(data.result() != null, "result", extractedFields);

        boolean needsReview = lookalikeRejected;

        BigDecimal subjectSum = BigDecimal.ZERO;
        boolean allSubjectsHaveTotal = !data.subjects().isEmpty();
        for (MarksheetSubject subject : data.subjects()) {
            if (subject.totalMarks() == null) {
                allSubjectsHaveTotal = false;
                warnings.add("Missing marks for subject: " + subject.subjectName());
            } else {
                subjectSum = subjectSum.add(subject.totalMarks());
                if (subject.maximumMarks() != null && subject.totalMarks().compareTo(subject.maximumMarks()) > 0) {
                    warnings.add("Subject marks (" + subject.totalMarks() + ") exceed maximum marks ("
                            + subject.maximumMarks() + ") for " + subject.subjectName());
                    needsReview = true;
                }
                if (subject.internalMarks() != null && subject.externalMarks() != null) {
                    BigDecimal componentSum = subject.internalMarks().add(subject.externalMarks());
                    if (componentSum.subtract(subject.totalMarks()).abs().compareTo(AMOUNT_TOLERANCE) > 0) {
                        warnings.add("Internal + external marks mismatch for subject " + subject.subjectName());
                        needsReview = true;
                    }
                }
            }
        }

        if (!data.subjects().isEmpty() && !allSubjectsHaveTotal && !missingFields.contains("subjectMarks")) {
            missingFields.add("subjectMarks");
        }

        if (allSubjectsHaveTotal && data.totalMarks() != null) {
            if (subjectSum.subtract(data.totalMarks()).abs().compareTo(AMOUNT_TOLERANCE) > 0) {
                warnings.add("Subject totals sum (" + subjectSum + ") does not match reported totalMarks ("
                        + data.totalMarks() + ")");
                needsReview = true;
            }
        }

        if (data.totalMarks() != null && data.maximumMarks() != null
                && data.totalMarks().compareTo(data.maximumMarks()) > 0) {
            warnings.add("Reported totalMarks exceeds maximumMarks");
            needsReview = true;
        }

        ExtractionStatus status = resolveStatus(needsReview, missingFields, extractedFields);
        return new ExtractionResult(
                "1.0",
                DocumentType.MARKSHEET,
                status,
                toMap(data),
                extractedFields,
                missingFields,
                List.copyOf(warnings),
                needsReview || status == ExtractionStatus.NEEDS_REVIEW
        );
    }

    private ExtractionStatus resolveStatus(boolean needsReview,
                                           List<String> missingFields,
                                           List<String> extractedFields) {
        if (extractedFields.isEmpty() && !needsReview) {
            return ExtractionStatus.FAILED;
        }
        if (needsReview) {
            return ExtractionStatus.NEEDS_REVIEW;
        }
        if (!missingFields.isEmpty()) {
            return ExtractionStatus.PARTIAL;
        }
        return ExtractionStatus.COMPLETED;
    }

    private void trackField(boolean present, String name,
                            List<String> extractedFields, List<String> missingFields) {
        if (present) {
            extractedFields.add(name);
        } else {
            missingFields.add(name);
        }
    }

    private void trackOptionalField(boolean present, String name, List<String> extractedFields) {
        if (present) {
            extractedFields.add(name);
        }
    }

    private Map<String, Object> toMap(Object dto) {
        return objectMapper.convertValue(dto, MAP_TYPE);
    }
}
