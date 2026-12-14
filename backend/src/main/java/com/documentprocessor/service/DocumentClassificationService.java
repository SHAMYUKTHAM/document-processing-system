package com.documentprocessor.service;

import com.documentprocessor.dto.DocumentClassificationResult;
import com.documentprocessor.entity.Document.Status;
import com.documentprocessor.entity.DocumentType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Content-based document classifier for INVOICE, RESUME, MARKSHEET, and OTHER.
 * Classifies strictly from normalized OCR text using weighted multi-indicator scoring.
 */
@Service
public class DocumentClassificationService {

    private static final int MIN_MEANINGFUL_TEXT_LENGTH = 15;
    private static final int MIN_MATCHED_INDICATORS = 2;
    private static final double AMBIGUITY_RUNNER_UP_MIN = 0.40;
    private static final double AMBIGUITY_MARGIN = 0.25;
    private static final double STRONG_COMPETING_FLOOR = 0.70;

    private static final Pattern NON_INVOICE_LOOKALIKE = Pattern.compile(
            "\\b(?:purchase\\s+order|p\\.?o\\.?\\s*(?:no\\.?|number|#)|quotation|quote\\s*(?:no\\.?|number)|delivery\\s+challan)\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern GENUINE_INVOICE_MARKER = Pattern.compile(
            "\\b(?:tax\\s+invoice|invoice\\s*(?:no\\.?|number|#|id))\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern JOB_DESC_LOOKALIKE = Pattern.compile(
            "\\b(?:job\\s+description|position\\s+overview|key\\s+responsibilities|required\\s+qualifications|preferred\\s+qualifications|apply\\s+now|equal\\s+opportunity\\s+employer|salary\\s+range)\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern EMAIL_OR_PHONE_MARKER = Pattern.compile(
            "[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}|\\+?\\d[\\d\\s\\-().]{7,18}\\d"
    );
    private static final Pattern SYLLABUS_LOOKALIKE = Pattern.compile(
            "\\b(?:course\\s+syllabus|syllabus|course\\s+objectives|learning\\s+outcomes|recommended\\s+textbooks?|module\\s+[0-9]+|unit\\s+[0-9]+|prerequisites?)\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern MARKSHEET_PROOF_MARKER = Pattern.compile(
            "\\b(?:statement\\s+of\\s+marks|mark\\s+statement|marks\\s+obtained|obtained\\s+marks)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private record IndicatorRule(String label, Pattern pattern, double weight) {
        static IndicatorRule of(String label, String regex, double weight) {
            return new IndicatorRule(label, Pattern.compile(regex, Pattern.CASE_INSENSITIVE), weight);
        }
    }

    private record CandidateScore(
            DocumentType type,
            double rawScore,
            double clampedScore,
            List<String> matchedIndicators
    ) {}

    public record ClassificationSummary(boolean requiresManualReview, String classificationReason) {}

    private static final List<IndicatorRule> INVOICE_RULES = List.of(
            IndicatorRule.of("tax invoice", "\\btax\\s+invoice\\b", 0.28),
            IndicatorRule.of("invoice number", "\\binvoice\\s*(?:no\\.?|number|#|id)\\b", 0.28),
            IndicatorRule.of("invoice date", "\\binvoice\\s+date\\b", 0.22),
            IndicatorRule.of("bill to", "\\bbill\\s+to\\b", 0.20),
            IndicatorRule.of("ship to", "\\bship\\s+to\\b", 0.16),
            IndicatorRule.of("subtotal", "\\bsub[\\s-]?total\\b", 0.20),
            IndicatorRule.of("total amount", "\\b(?:total\\s+amount|grand\\s+total|amount\\s+due|balance\\s+due)\\b", 0.26),
            IndicatorRule.of("payment due", "\\b(?:payment\\s+due|due\\s+date|net\\s+\\d+)\\b", 0.20),
            IndicatorRule.of("gst/tax id", "\\b(?:gstin|gst)\\b", 0.22),
            IndicatorRule.of("cgst", "\\bcgst\\b", 0.18),
            IndicatorRule.of("sgst", "\\bsgst\\b", 0.18),
            IndicatorRule.of("igst", "\\bigst\\b", 0.18),
            IndicatorRule.of("tax", "\\btax(?!\\s+invoice)\\b", 0.10),
            IndicatorRule.of("invoice", "\\binvoice\\b", 0.14)
    );

    private static final List<IndicatorRule> RESUME_RULES = List.of(
            IndicatorRule.of("career objective", "\\bcareer\\s+objective\\b", 0.28),
            IndicatorRule.of("professional summary", "\\b(?:professional|executive|career)\\s+summary\\b", 0.28),
            IndicatorRule.of("work experience", "\\b(?:work|professional)\\s+experience\\b", 0.28),
            IndicatorRule.of("employment history", "\\bemployment\\s+history\\b", 0.26),
            IndicatorRule.of("technical skills", "\\b(?:technical|key|core)\\s+skills\\b", 0.26),
            IndicatorRule.of("skills", "\\bskills\\b", 0.14),
            IndicatorRule.of("projects", "\\b(?:key\\s+|academic\\s+|personal\\s+)?projects\\b", 0.22),
            IndicatorRule.of("certifications", "\\bcertifications?\\b", 0.22),
            IndicatorRule.of("education", "\\beducation\\b", 0.14),
            IndicatorRule.of("curriculum vitae/resume", "\\b(?:curriculum\\s+vitae|resume)\\b", 0.22),
            IndicatorRule.of("internship", "\\binternships?\\b", 0.16)
    );

    private static final List<IndicatorRule> MARKSHEET_RULES = List.of(
            IndicatorRule.of("mark statement", "\\b(?:mark\\s+statement|statement\\s+of\\s+marks|marks\\s+statement|grade\\s+card)\\b", 0.30),
            IndicatorRule.of("register number", "\\b(?:register|registration)\\s*(?:no\\.?|number)\\b|\\broll\\s*(?:no\\.?|number)\\b", 0.28),
            IndicatorRule.of("subject code", "\\b(?:subject|course)\\s+code\\b", 0.24),
            IndicatorRule.of("subject name", "\\b(?:subject|course)\\s+(?:name|title)\\b", 0.20),
            IndicatorRule.of("marks obtained", "\\b(?:marks\\s+obtained|obtained\\s+marks)\\b", 0.28),
            IndicatorRule.of("maximum marks", "\\b(?:maximum|max\\.?)\\s+marks\\b", 0.24),
            IndicatorRule.of("total marks", "\\btotal\\s+marks\\b", 0.24),
            IndicatorRule.of("cgpa/sgpa", "\\b(?:cgpa|sgpa)\\b", 0.28),
            IndicatorRule.of("examination", "\\bexamination\\b", 0.18),
            IndicatorRule.of("semester", "\\bsemester\\b", 0.18),
            IndicatorRule.of("grade", "\\bgrade(?:\\s+point)?\\b", 0.14)
    );

    private static final Map<DocumentType, List<IndicatorRule>> RULES_BY_TYPE = new EnumMap<>(Map.of(
            DocumentType.INVOICE, INVOICE_RULES,
            DocumentType.RESUME, RESUME_RULES,
            DocumentType.MARKSHEET, MARKSHEET_RULES
    ));

    private double confidenceThreshold = 0.70;

    public DocumentClassificationService() {
    }

    public DocumentClassificationService(
            @Value("${app.classification.confidence-threshold:0.70}") double confidenceThreshold) {
        setConfidenceThreshold(confidenceThreshold);
    }

    @Value("${app.classification.confidence-threshold:0.70}")
    public void setConfidenceThreshold(double confidenceThreshold) {
        this.confidenceThreshold = Math.max(0.0, Math.min(1.0, confidenceThreshold));
    }

    public double getConfidenceThreshold() {
        return confidenceThreshold;
    }

    public DocumentClassificationResult classify(String ocrText) {
        String normalizedText = normalizeText(ocrText);
        if (normalizedText.isEmpty()) {
            return new DocumentClassificationResult(
                    DocumentType.OTHER,
                    0.0,
                    List.of(),
                    "OCR extracted text is empty; manual review required",
                    true
            );
        }

        if (normalizedText.length() < MIN_MEANINGFUL_TEXT_LENGTH) {
            return new DocumentClassificationResult(
                    DocumentType.OTHER,
                    0.0,
                    List.of(),
                    "OCR extracted text is too short for reliable classification; manual review required",
                    true
            );
        }

        List<CandidateScore> scores = RULES_BY_TYPE.entrySet().stream()
                .map(entry -> scoreCategory(entry.getKey(), entry.getValue(), normalizedText))
                .sorted(Comparator.comparingDouble(CandidateScore::rawScore).reversed())
                .toList();

        CandidateScore top = scores.get(0);
        CandidateScore runnerUp = scores.size() > 1
                ? scores.get(1)
                : new CandidateScore(DocumentType.OTHER, 0.0, 0.0, List.of());

        if (top.matchedIndicators().isEmpty()) {
            return new DocumentClassificationResult(
                    DocumentType.OTHER,
                    0.0,
                    List.of(),
                    "No document-specific indicators matched OCR content",
                    true
            );
        }

        double effectiveConfidence = top.clampedScore();
        boolean closeCompetition = runnerUp.rawScore() >= AMBIGUITY_RUNNER_UP_MIN
                && (top.rawScore() - runnerUp.rawScore()) < AMBIGUITY_MARGIN;
        boolean strongCompetingCandidate = runnerUp.rawScore() >= Math.min(confidenceThreshold, STRONG_COMPETING_FLOOR);
        boolean ambiguous = closeCompetition || strongCompetingCandidate;

        if (ambiguous) {
            double penalty = Math.min(0.45, runnerUp.clampedScore() * 0.55);
            double penalized = clampConfidence(top.clampedScore() - penalty);
            effectiveConfidence = Math.min(penalized, Math.max(0.0, confidenceThreshold - 0.05));
        }

        effectiveConfidence = roundConfidence(effectiveConfidence);

        if (top.matchedIndicators().size() < MIN_MATCHED_INDICATORS) {
            return new DocumentClassificationResult(
                    DocumentType.OTHER,
                    roundConfidence(Math.min(effectiveConfidence, 0.50)),
                    top.matchedIndicators(),
                    "Insufficient indicators (" + top.matchedIndicators().size()
                            + " matched for " + top.type() + "); minimum " + MIN_MATCHED_INDICATORS + " required",
                    true
            );
        }

        if (ambiguous) {
            return new DocumentClassificationResult(
                    DocumentType.OTHER,
                    effectiveConfidence,
                    top.matchedIndicators(),
                    "Ambiguous document indicators between " + top.type()
                            + " (raw " + formatDecimal(top.rawScore()) + ") and " + runnerUp.type()
                            + " (raw " + formatDecimal(runnerUp.rawScore()) + "); manual review required",
                    true
            );
        }

        if (effectiveConfidence < confidenceThreshold) {
            return new DocumentClassificationResult(
                    DocumentType.OTHER,
                    effectiveConfidence,
                    top.matchedIndicators(),
                    "Classification confidence " + formatDecimal(effectiveConfidence)
                            + " is below threshold " + formatDecimal(confidenceThreshold)
                            + " (top candidate: " + top.type() + ")",
                    true
            );
        }

        String lookalikeReason = detectLookalikeReason(top.type(), normalizedText);
        if (lookalikeReason != null) {
            return new DocumentClassificationResult(
                    DocumentType.OTHER,
                    roundConfidence(Math.min(effectiveConfidence, Math.max(0.0, confidenceThreshold - 0.15))),
                    top.matchedIndicators(),
                    lookalikeReason,
                    true
            );
        }

        return new DocumentClassificationResult(
                top.type(),
                effectiveConfidence,
                top.matchedIndicators(),
                "Classified as " + top.type() + " based on " + top.matchedIndicators().size()
                        + " indicators (confidence " + formatDecimal(effectiveConfidence) + ")",
                false
        );
    }

    /**
     * Evaluates OCR content while preserving a manually requested document type for verification.
     */
    public DocumentClassificationResult classifyForRequestedType(String ocrText, DocumentType requestedDocumentType) {
        DocumentClassificationResult baseResult = classify(ocrText);

        if (requestedDocumentType == null
                || requestedDocumentType == DocumentType.AUTO
                || requestedDocumentType == DocumentType.OTHER) {
            return baseResult;
        }

        if (baseResult.detectedDocumentType() != requestedDocumentType) {
            String reason = "Manual review required: requested " + requestedDocumentType
                    + " conflicts with content-detected " + baseResult.detectedDocumentType()
                    + " (" + baseResult.classificationReason() + ")";
            return new DocumentClassificationResult(
                    baseResult.detectedDocumentType(),
                    baseResult.classificationConfidence(),
                    baseResult.matchedIndicators(),
                    reason,
                    true
            );
        }

        String reason = "Content verified requested type " + requestedDocumentType
                + " (confidence " + formatDecimal(baseResult.classificationConfidence()) + ")";
        return new DocumentClassificationResult(
                baseResult.detectedDocumentType(),
                baseResult.classificationConfidence(),
                baseResult.matchedIndicators(),
                reason,
                baseResult.requiresManualReview()
        );
    }

    /**
     * Derives consistent manual-review flags and reason strings from persisted document metadata.
     */
    public ClassificationSummary summarizePersisted(Status status,
                                                    DocumentType requestedDocumentType,
                                                    DocumentType detectedDocumentType,
                                                    Double classificationConfidence) {
        if (detectedDocumentType == null) {
            if (status == Status.FAILED) {
                return new ClassificationSummary(true, "Processing failed before classification completed");
            }
            if (status == Status.COMPLETED) {
                return new ClassificationSummary(false, "Legacy processed document without classification metadata");
            }
            return new ClassificationSummary(false, null);
        }

        DocumentType effectiveRequested = requestedDocumentType != null ? requestedDocumentType : DocumentType.AUTO;
        double confidence = classificationConfidence != null ? classificationConfidence : 0.0;

        if (effectiveRequested != DocumentType.AUTO
                && effectiveRequested != DocumentType.OTHER
                && detectedDocumentType != effectiveRequested) {
            return new ClassificationSummary(
                    true,
                    "Manual review required: requested " + effectiveRequested
                            + " conflicts with detected " + detectedDocumentType
                            + " (confidence " + formatDecimal(confidence) + ")"
            );
        }

        if (detectedDocumentType == DocumentType.OTHER || confidence < confidenceThreshold) {
            return new ClassificationSummary(
                    true,
                    "Manual review required: detected " + detectedDocumentType
                            + " with confidence " + formatDecimal(confidence)
                            + " (threshold " + formatDecimal(confidenceThreshold) + ")"
            );
        }

        String prefix = (effectiveRequested == DocumentType.AUTO)
                ? "Automatically classified as "
                : "Content verified requested type ";
        return new ClassificationSummary(
                false,
                prefix + detectedDocumentType + " (confidence " + formatDecimal(confidence) + ")"
        );
    }

    String normalizeText(String ocrText) {
        if (ocrText == null) {
            return "";
        }
        return ocrText
                .toLowerCase(Locale.ROOT)
                .replaceAll("[\\r\\n\\t]+", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private String detectLookalikeReason(DocumentType candidateType, String normalizedText) {
        if (candidateType == DocumentType.INVOICE
                && NON_INVOICE_LOOKALIKE.matcher(normalizedText).find()
                && !GENUINE_INVOICE_MARKER.matcher(normalizedText).find()) {
            return "Document resembles a Purchase Order, Quotation, or Delivery Challan rather than an Invoice; manual review required";
        }
        if (candidateType == DocumentType.RESUME) {
            var m = JOB_DESC_LOOKALIKE.matcher(normalizedText);
            int hits = 0;
            while (m.find()) hits++;
            if (hits >= 2 || (normalizedText.contains("job description") && !EMAIL_OR_PHONE_MARKER.matcher(normalizedText).find())) {
                return "Document resembles a Job Description rather than a candidate Resume; manual review required";
            }
        }
        if (candidateType == DocumentType.MARKSHEET) {
            var m = SYLLABUS_LOOKALIKE.matcher(normalizedText);
            int hits = 0;
            while (m.find()) hits++;
            if (hits >= 2 || (normalizedText.contains("syllabus") && !MARKSHEET_PROOF_MARKER.matcher(normalizedText).find())) {
                return "Document resembles a Syllabus or Course Catalog rather than a Marksheet; manual review required";
            }
        }
        return null;
    }

    private CandidateScore scoreCategory(DocumentType type, List<IndicatorRule> rules, String normalizedText) {
        double rawScore = 0.0;
        List<String> matched = new ArrayList<>();

        for (IndicatorRule rule : rules) {
            if (rule.pattern().matcher(normalizedText).find()) {
                matched.add(rule.label());
                rawScore += rule.weight();
            }
        }

        // Prevent compound phrases from double-counting their embedded base tokens
        if (type == DocumentType.INVOICE
                && matched.contains("invoice")
                && (matched.contains("tax invoice") || matched.contains("invoice number") || matched.contains("invoice date"))) {
            rawScore -= 0.14;
            matched.remove("invoice");
        }
        if (type == DocumentType.RESUME
                && matched.contains("skills")
                && matched.contains("technical skills")) {
            rawScore -= 0.14;
            matched.remove("skills");
        }

        return new CandidateScore(type, roundConfidenceRaw(rawScore), clampConfidence(rawScore), matched);
    }

    Map<DocumentType, Double> scoreAllRaw(String ocrText) {
        String normalizedText = normalizeText(ocrText);
        Map<DocumentType, Double> rawScores = new EnumMap<>(DocumentType.class);
        for (Map.Entry<DocumentType, List<IndicatorRule>> entry : RULES_BY_TYPE.entrySet()) {
            rawScores.put(entry.getKey(), scoreCategory(entry.getKey(), entry.getValue(), normalizedText).rawScore());
        }
        return rawScores;
    }

    private double roundConfidenceRaw(double value) {
        return Math.round(Math.max(0.0, value) * 10000.0) / 10000.0;
    }

    private double clampConfidence(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    private double roundConfidence(double value) {
        return Math.round(clampConfidence(value) * 10000.0) / 10000.0;
    }

    private String formatDecimal(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }
}
