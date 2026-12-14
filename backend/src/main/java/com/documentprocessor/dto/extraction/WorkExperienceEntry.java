package com.documentprocessor.dto.extraction;

public record WorkExperienceEntry(
        String company,
        String designation,
        String startDate,
        String endDate,
        String description
) {}
