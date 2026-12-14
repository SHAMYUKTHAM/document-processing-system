package com.documentprocessor.service.extraction;

import com.documentprocessor.dto.extraction.ExtractionResult;
import com.documentprocessor.dto.extraction.MarksheetData;
import com.documentprocessor.dto.extraction.MarksheetSubject;
import com.documentprocessor.entity.DocumentType;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts student, exam, subject-level marks, totals, percentage, grade, and result
 * from marksheet OCR text. Rejects syllabus / course catalog lookalikes.
 */
@Component
public class MarksheetExtractor implements DocumentExtractor {

    private static final Pattern SYLLABUS_LOOKALIKE = Pattern.compile(
            "\\b(?:course\\s+syllabus|syllabus|course\\s+objectives|learning\\s+outcomes|recommended\\s+textbooks?|reference\\s+books?|module\\s+[0-9]+|unit\\s+[0-9]+|prerequisites?)\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern MARKS_EVIDENCE = Pattern.compile(
            "\\b(?:statement\\s+of\\s+marks|mark\\s+statement|marks\\s+obtained|obtained\\s+marks|register\\s*(?:no\\.?|number)|roll\\s*(?:no\\.?|number)|cgpa|sgpa)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern STUDENT_NAME_PATTERN = Pattern.compile(
            "(?im)^(?:student\\s+name|candidate\\s+name|name\\s+of\\s+(?:the\\s+)?(?:student|candidate)|name)\\s*[:\\-]\\s*(.+)$"
    );
    private static final Pattern REGISTER_NUMBER_PATTERN = Pattern.compile(
            "(?im)^(?:register(?:\\s+no\\.?|\\s+number)?|registration\\s*(?:no\\.?|number)|reg\\.?\\s*no\\.?|roll\\s*(?:no\\.?|number)|enrollment\\s*(?:no\\.?|number))\\s*[:\\-#]?\\s*([A-Z0-9\\-/]+)\\b"
    );
    private static final Pattern INSTITUTION_PATTERN = Pattern.compile(
            "(?im)^(?:institution(?:\\s+name)?|university|college|school|board)\\s*[:\\-]\\s*(.+)$"
    );
    private static final Pattern EXAM_PATTERN = Pattern.compile(
            "(?im)^(?:examination(?:\\s+name)?|exam(?:\\s+name)?|programme|degree)\\s*[:\\-]\\s*(.+)$"
    );
    private static final Pattern ACADEMIC_YEAR_PATTERN = Pattern.compile(
            "(?im)^(?:academic\\s+year|session|year)\\s*[:\\-]\\s*(.+)$"
    );
    private static final Pattern SEMESTER_PATTERN = Pattern.compile(
            "(?im)^(?:semester|sem)\\s*[:\\-]\\s*(.+)$"
    );
    private static final Pattern TOTAL_WITH_MAX_PATTERN = Pattern.compile(
            "(?im)^(?:grand\\s+total|total\\s+marks(?:\\s+obtained)?|aggregate\\s+marks)\\s*[:\\-]\\s*(\\d+(?:\\.\\d+)?)\\s*(?:/|out\\s+of)\\s*(\\d+(?:\\.\\d+)?)\\b"
    );
    private static final Pattern TOTAL_SINGLE_PATTERN = Pattern.compile(
            "(?im)^(?:grand\\s+total|total\\s+marks(?:\\s+obtained)?|aggregate\\s+marks)\\s*[:\\-]\\s*(\\d+(?:\\.\\d+)?)\\b"
    );
    private static final Pattern MAX_MARKS_PATTERN = Pattern.compile(
            "(?im)^(?:maximum\\s+marks|max\\.?\\s+marks|total\\s+maximum\\s+marks)\\s*[:\\-]\\s*(\\d+(?:\\.\\d+)?)\\b"
    );
    private static final Pattern PERCENTAGE_PATTERN = Pattern.compile(
            "(?im)^(?:percentage|percent|%)\\s*[:\\-]\\s*(\\d+(?:\\.\\d+)?)\\s*%?\\b"
    );
    private static final Pattern GRADE_PATTERN = Pattern.compile(
            "(?im)^(?:overall\\s+grade|cgpa|sgpa|grade)\\s*[:\\-]\\s*([A-Za-z0-9+.]+(?:\\s*\\([^)]+\\))?)\\b"
    );
    private static final Pattern RESULT_PATTERN = Pattern.compile(
            "(?im)^(?:result|final\\s+result|status)\\s*[:\\-]\\s*([A-Za-z\\s]+)$"
    );

    // CODE NAME INTERNAL EXTERNAL TOTAL MAX GRADE RESULT
    private static final Pattern SUBJECT_FULL_ROW = Pattern.compile(
            "^([A-Z]{2,6}[- ]?\\d{2,4}[A-Z]?)\\s+(.+?)\\s+(\\d+(?:\\.\\d+)?)\\s+(\\d+(?:\\.\\d+)?)\\s+(\\d+(?:\\.\\d+)?)\\s+(\\d+(?:\\.\\d+)?)(?:\\s+([A-Z][+\\-]?|O|S))?(?:\\s+(PASS|FAIL|P|F))?$",
            Pattern.CASE_INSENSITIVE
    );
    // CODE NAME TOTAL MAX [GRADE] [RESULT]
    private static final Pattern SUBJECT_CODE_ROW = Pattern.compile(
            "^([A-Z]{2,6}[- ]?\\d{2,4}[A-Z]?)\\s+(.+?)\\s+(\\d+(?:\\.\\d+)?)(?:\\s*(?:/|\\s)\\s*(\\d+(?:\\.\\d+)?))?(?:\\s+([A-Z][+\\-]?|O|S))?(?:\\s+(PASS|FAIL|P|F))?$",
            Pattern.CASE_INSENSITIVE
    );
    // CODE NAME [MISSING MARKS]
    private static final Pattern SUBJECT_CODE_MISSING_MARKS = Pattern.compile(
            "^([A-Z]{2,6}[- ]?\\d{2,4}[A-Z]?)\\s+([A-Za-z][A-Za-z0-9 &/\\-]{2,60}?)(?:\\s+(?:AB|ABSENT|NA|-|--))?(?:\\s+(PASS|FAIL))?$",
            Pattern.CASE_INSENSITIVE
    );

    private final ExtractionValidationService validationService;

    public MarksheetExtractor(ExtractionValidationService validationService) {
        this.validationService = validationService;
    }

    @Override
    public DocumentType supportedType() {
        return DocumentType.MARKSHEET;
    }

    @Override
    public ExtractionResult extract(String ocrText) {
        List<String> warnings = new ArrayList<>();
        List<String> lines = OcrTextHelper.toCleanLines(ocrText);

        if (lines.isEmpty()) {
            warnings.add("OCR text is empty");
            return validationService.finalizeMarksheetExtraction(emptyMarksheet(), warnings, true);
        }

        String joinedText = String.join("\n", lines);
        int syllabusHits = countMatches(SYLLABUS_LOOKALIKE, joinedText);
        if (syllabusHits >= 2 || (joinedText.toLowerCase(Locale.ROOT).contains("syllabus")
                && !MARKS_EVIDENCE.matcher(joinedText).find())) {
            warnings.add("Document appears to be a Syllabus or Course Catalog rather than a Marksheet");
            return validationService.finalizeMarksheetExtraction(emptyMarksheet(), warnings, true);
        }

        String studentName = matchFirstGroup(STUDENT_NAME_PATTERN, joinedText);
        String registerNumber = matchFirstGroup(REGISTER_NUMBER_PATTERN, joinedText);
        String institutionName = matchFirstGroup(INSTITUTION_PATTERN, joinedText);
        if (institutionName == null) {
            institutionName = inferInstitutionHeader(lines);
        }
        String examinationName = matchFirstGroup(EXAM_PATTERN, joinedText);
        String academicYear = matchFirstGroup(ACADEMIC_YEAR_PATTERN, joinedText);
        String semester = matchFirstGroup(SEMESTER_PATTERN, joinedText);

        List<MarksheetSubject> subjects = extractSubjects(lines);

        BigDecimal totalMarks = null;
        BigDecimal maximumMarks = null;
        Matcher totalWithMax = TOTAL_WITH_MAX_PATTERN.matcher(joinedText);
        if (totalWithMax.find()) {
            totalMarks = OcrTextHelper.parseAmount(totalWithMax.group(1));
            maximumMarks = OcrTextHelper.parseAmount(totalWithMax.group(2));
        } else {
            String singleTotal = matchFirstGroup(TOTAL_SINGLE_PATTERN, joinedText);
            if (singleTotal != null) {
                totalMarks = OcrTextHelper.parseAmount(singleTotal);
            }
            String maxRaw = matchFirstGroup(MAX_MARKS_PATTERN, joinedText);
            if (maxRaw != null) {
                maximumMarks = OcrTextHelper.parseAmount(maxRaw);
            }
        }

        if (maximumMarks == null && !subjects.isEmpty()) {
            BigDecimal sumMax = BigDecimal.ZERO;
            boolean allHaveMax = true;
            for (MarksheetSubject subject : subjects) {
                if (subject.maximumMarks() == null) {
                    allHaveMax = false;
                    break;
                }
                sumMax = sumMax.add(subject.maximumMarks());
            }
            if (allHaveMax && sumMax.compareTo(BigDecimal.ZERO) > 0) {
                maximumMarks = sumMax;
            }
        }

        BigDecimal percentage = null;
        String rawPercentage = matchFirstGroup(PERCENTAGE_PATTERN, joinedText);
        if (rawPercentage != null) {
            percentage = OcrTextHelper.parseAmount(rawPercentage);
        } else if (totalMarks != null && maximumMarks != null && maximumMarks.compareTo(BigDecimal.ZERO) > 0) {
            percentage = totalMarks.multiply(BigDecimal.valueOf(100))
                    .divide(maximumMarks, 2, RoundingMode.HALF_UP);
        }

        String grade = matchFirstGroup(GRADE_PATTERN, joinedText);
        String result = matchFirstGroup(RESULT_PATTERN, joinedText);

        MarksheetData data = new MarksheetData(
                studentName,
                registerNumber,
                institutionName,
                examinationName,
                academicYear,
                semester,
                subjects,
                totalMarks,
                maximumMarks,
                percentage,
                grade,
                result
        );

        return validationService.finalizeMarksheetExtraction(data, warnings, false);
    }

    private MarksheetData emptyMarksheet() {
        return new MarksheetData(
                null, null, null, null, null, null,
                List.of(), null, null, null, null, null
        );
    }

    private int countMatches(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        Set<String> unique = new LinkedHashSet<>();
        while (m.find()) {
            unique.add(m.group().toLowerCase(Locale.ROOT));
        }
        return unique.size();
    }

    private String inferInstitutionHeader(List<String> lines) {
        int limit = Math.min(lines.size(), 3);
        for (int i = 0; i < limit; i++) {
            String line = lines.get(i);
            String lower = line.toLowerCase(Locale.ROOT);
            if ((lower.contains("university") || lower.contains("college") || lower.contains("board") || lower.contains("institute"))
                    && !lower.contains("examination:")) {
                return line;
            }
        }
        return null;
    }

    private List<MarksheetSubject> extractSubjects(List<String> lines) {
        List<MarksheetSubject> subjects = new ArrayList<>();
        for (String rawLine : lines) {
            String line = rawLine.replace('|', ' ').replaceAll(" +", " ").trim();
            String lower = line.toLowerCase(Locale.ROOT);
            if (lower.startsWith("subject code") || lower.startsWith("course code")
                    || lower.startsWith("total") || lower.startsWith("grand total")
                    || lower.startsWith("register") || lower.startsWith("student")
                    || lower.startsWith("examination") || lower.startsWith("result")) {
                continue;
            }

            Matcher full = SUBJECT_FULL_ROW.matcher(line);
            if (full.find()) {
                subjects.add(new MarksheetSubject(
                        full.group(1).trim(),
                        full.group(2).trim(),
                        OcrTextHelper.parseAmount(full.group(3)),
                        OcrTextHelper.parseAmount(full.group(4)),
                        OcrTextHelper.parseAmount(full.group(5)),
                        OcrTextHelper.parseAmount(full.group(6)),
                        full.group(7) != null ? full.group(7).trim() : null,
                        full.group(8) != null ? full.group(8).trim().toUpperCase(Locale.ROOT) : null
                ));
                continue;
            }

            Matcher compact = SUBJECT_CODE_ROW.matcher(line);
            if (compact.find()) {
                subjects.add(new MarksheetSubject(
                        compact.group(1).trim(),
                        compact.group(2).trim(),
                        null,
                        null,
                        OcrTextHelper.parseAmount(compact.group(3)),
                        OcrTextHelper.parseAmount(compact.group(4)),
                        compact.group(5) != null ? compact.group(5).trim() : null,
                        compact.group(6) != null ? compact.group(6).trim().toUpperCase(Locale.ROOT) : null
                ));
                continue;
            }

            Matcher missingMarks = SUBJECT_CODE_MISSING_MARKS.matcher(line);
            if (missingMarks.find()) {
                subjects.add(new MarksheetSubject(
                        missingMarks.group(1).trim(),
                        missingMarks.group(2).trim(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        missingMarks.group(3) != null ? missingMarks.group(3).trim().toUpperCase(Locale.ROOT) : null
                ));
            }
        }
        return subjects;
    }

    private String matchFirstGroup(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        if (m.find()) {
            String value = m.group(1).trim();
            return value.isEmpty() ? null : value;
        }
        return null;
    }
}
