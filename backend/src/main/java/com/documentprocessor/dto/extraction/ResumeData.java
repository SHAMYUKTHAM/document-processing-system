package com.documentprocessor.dto.extraction;

import java.util.List;

public record ResumeData(
        String candidateName,
        String email,
        String phone,
        String location,
        String professionalSummary,
        List<String> technicalSkills,
        List<String> programmingLanguages,
        List<String> frameworks,
        List<String> databases,
        List<EducationEntry> education,
        List<WorkExperienceEntry> workExperience,
        List<String> certifications,
        List<String> projects
) {
    public ResumeData {
        technicalSkills = technicalSkills != null ? List.copyOf(technicalSkills) : List.of();
        programmingLanguages = programmingLanguages != null ? List.copyOf(programmingLanguages) : List.of();
        frameworks = frameworks != null ? List.copyOf(frameworks) : List.of();
        databases = databases != null ? List.copyOf(databases) : List.of();
        education = education != null ? List.copyOf(education) : List.of();
        workExperience = workExperience != null ? List.copyOf(workExperience) : List.of();
        certifications = certifications != null ? List.copyOf(certifications) : List.of();
        projects = projects != null ? List.copyOf(projects) : List.of();
    }
}
