package com.documentprocessor.dto.extraction;

import java.math.BigDecimal;

public record MarksheetSubject(
        String subjectCode,
        String subjectName,
        BigDecimal internalMarks,
        BigDecimal externalMarks,
        BigDecimal totalMarks,
        BigDecimal maximumMarks,
        String grade,
        String result
) {}
