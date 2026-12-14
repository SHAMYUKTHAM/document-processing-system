package com.documentprocessor.dto.extraction;

import java.math.BigDecimal;
import java.util.List;

public record MarksheetData(
        String studentName,
        String registerNumber,
        String institutionName,
        String examinationName,
        String academicYear,
        String semester,
        List<MarksheetSubject> subjects,
        BigDecimal totalMarks,
        BigDecimal maximumMarks,
        BigDecimal percentage,
        String grade,
        String result
) {
    public MarksheetData {
        subjects = subjects != null ? List.copyOf(subjects) : List.of();
    }
}
