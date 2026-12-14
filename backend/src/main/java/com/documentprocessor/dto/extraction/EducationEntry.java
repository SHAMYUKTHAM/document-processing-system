package com.documentprocessor.dto.extraction;

public record EducationEntry(
        String institution,
        String degree,
        String fieldOfStudy,
        String startYear,
        String endYear,
        String gradeOrPercentage
) {}
