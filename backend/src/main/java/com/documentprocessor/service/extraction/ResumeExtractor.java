package com.documentprocessor.service.extraction;

import com.documentprocessor.dto.extraction.EducationEntry;
import com.documentprocessor.dto.extraction.ExtractionResult;
import com.documentprocessor.dto.extraction.ResumeData;
import com.documentprocessor.dto.extraction.WorkExperienceEntry;
import com.documentprocessor.entity.DocumentType;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts structured candidate details, skills, education, work experience,
 * certifications, and projects from resume OCR text.
 * Rejects job descriptions mimicking resume headers and avoids fabricating candidate names.
 */
@Component
public class ResumeExtractor implements DocumentExtractor {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("\\b([A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,})\\b");
    private static final Pattern PHONE_PATTERN =
            Pattern.compile("(?<!\\d)(\\+?[0-9][0-9\\s\\-().]{7,18}[0-9])(?!\\d)");
    private static final Pattern LOCATION_PATTERN =
            Pattern.compile("(?im)^(?:location|address|city)\\s*[:\\-]\\s*(.+)$");
    private static final Pattern CANDIDATE_NAME_LABEL =
            Pattern.compile("(?im)^(?:candidate\\s+name|full\\s+name|name)\\s*[:\\-]\\s*(.+)$");
    private static final Pattern YEAR_RANGE_PATTERN =
            Pattern.compile("\\b((?:19|20)\\d{2})\\s*[-–to]+\\s*((?:19|20)\\d{2}|present|current)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern SINGLE_YEAR_PATTERN =
            Pattern.compile("\\b((?:19|20)\\d{2})\\b");
    private static final Pattern GRADE_PATTERN =
            Pattern.compile("(?i)\\b(?:cgpa|gpa|grade|percentage)\\s*[:\\-]?\\s*([0-9]+(?:\\.[0-9]+)?%?)\\b|\\b([0-9]{2}(?:\\.[0-9]+)?%)\\b");

    private static final Pattern JOB_DESCRIPTION_PATTERN = Pattern.compile(
            "\\b(?:job\\s+description|position\\s+overview|role\\s+responsibilities|key\\s+responsibilities|required\\s+qualifications|preferred\\s+qualifications|what\\s+you\\s+will\\s+do|apply\\s+now|equal\\s+opportunity\\s+employer|salary\\s+range)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern NON_CANDIDATE_LINE_WORDS = Pattern.compile(
            "\\b(?:resume|curriculum\\s+vitae|cv|summary|objective|experience|skills|education|projects|certifications|university|college|institute|school|inc\\.?|ltd\\.?|llc|pvt|corp|corporation|technologies|solutions|systems|engineer|developer|architect|manager|email|phone)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Set<String> KNOWN_LANGUAGES = Set.of(
            "java", "python", "javascript", "typescript", "c++", "c#", "go", "golang", "rust", "kotlin", "scala", "sql", "php", "ruby"
    );
    private static final Set<String> KNOWN_FRAMEWORKS = Set.of(
            "spring boot", "spring", "react", "angular", "vue", "next.js", "node.js", "express", "django", "flask", "fastapi", "hibernate", "tailwind css"
    );
    private static final Set<String> KNOWN_DATABASES = Set.of(
            "postgresql", "postgres", "mysql", "mongodb", "redis", "oracle", "dynamodb", "sqlite", "h2", "cassandra", "elasticsearch"
    );

    private enum Section {
        HEADER, SUMMARY, SKILLS, EXPERIENCE, EDUCATION, CERTIFICATIONS, PROJECTS
    }

    private final ExtractionValidationService validationService;

    public ResumeExtractor(ExtractionValidationService validationService) {
        this.validationService = validationService;
    }

    @Override
    public DocumentType supportedType() {
        return DocumentType.RESUME;
    }

    @Override
    public ExtractionResult extract(String ocrText) {
        List<String> warnings = new ArrayList<>();
        List<String> lines = OcrTextHelper.toCleanLines(ocrText);

        if (lines.isEmpty()) {
            warnings.add("OCR text is empty");
            return validationService.finalizeResumeExtraction(emptyResume(), warnings, true);
        }

        String joinedText = String.join("\n", lines);
        String email = extractValidEmail(joinedText);
        String phone = extractPhone(lines);

        int jdHits = countMatches(JOB_DESCRIPTION_PATTERN, joinedText);
        if (jdHits >= 2 || (joinedText.toLowerCase(Locale.ROOT).contains("job description") && email == null && phone == null)) {
            warnings.add("Document appears to be a Job Description rather than a candidate Resume");
            return validationService.finalizeResumeExtraction(emptyResume(), warnings, true);
        }

        Map<Section, List<String>> sections = partitionSections(lines);
        String location = matchFirstGroup(LOCATION_PATTERN, joinedText);
        String candidateName = extractCandidateName(lines, joinedText);

        List<String> summaryLines = sections.getOrDefault(Section.SUMMARY, List.of());
        String professionalSummary = summaryLines.isEmpty() ? null : String.join(" ", summaryLines);

        Set<String> allSkills = new LinkedHashSet<>();
        Set<String> languages = new LinkedHashSet<>();
        Set<String> frameworks = new LinkedHashSet<>();
        Set<String> databases = new LinkedHashSet<>();
        extractSkills(sections.getOrDefault(Section.SKILLS, List.of()), joinedText, allSkills, languages, frameworks, databases);

        List<EducationEntry> education = parseEducation(sections.getOrDefault(Section.EDUCATION, List.of()));
        List<WorkExperienceEntry> workExperience = parseWorkExperience(sections.getOrDefault(Section.EXPERIENCE, List.of()));
        List<String> certifications = parseListSection(sections.getOrDefault(Section.CERTIFICATIONS, List.of()));
        List<String> projects = parseListSection(sections.getOrDefault(Section.PROJECTS, List.of()));

        ResumeData data = new ResumeData(
                candidateName,
                email,
                phone,
                location,
                professionalSummary,
                List.copyOf(allSkills),
                List.copyOf(languages),
                List.copyOf(frameworks),
                List.copyOf(databases),
                education,
                workExperience,
                certifications,
                projects
        );

        return validationService.finalizeResumeExtraction(data, warnings, false);
    }

    private ResumeData emptyResume() {
        return new ResumeData(
                null, null, null, null, null,
                List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of()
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

    private String extractValidEmail(String text) {
        Matcher m = EMAIL_PATTERN.matcher(text);
        if (m.find()) {
            String candidate = m.group(1).trim();
            if (candidate.length() <= 254 && !candidate.contains("..")) {
                return candidate;
            }
        }
        return null;
    }

    private String extractPhone(List<String> lines) {
        for (String line : lines) {
            Matcher m = PHONE_PATTERN.matcher(line);
            while (m.find()) {
                String token = m.group(1).trim();
                String digitsOnly = token.replaceAll("\\D", "");
                // Avoid matching year ranges like 2020-2024 (8 digits with single hyphen)
                if (token.matches("^(?:19|20)\\d{2}\\s*[-–]\\s*(?:19|20)\\d{2}$")) {
                    continue;
                }
                if (digitsOnly.length() >= 8 && digitsOnly.length() <= 15) {
                    return token;
                }
            }
        }
        return null;
    }

    private String extractCandidateName(List<String> lines, String joinedText) {
        String labeled = matchFirstGroup(CANDIDATE_NAME_LABEL, joinedText);
        if (labeled != null && !NON_CANDIDATE_LINE_WORDS.matcher(labeled).find()) {
            return labeled;
        }
        int limit = Math.min(lines.size(), 3);
        for (int i = 0; i < limit; i++) {
            String line = lines.get(i).trim();
            if (EMAIL_PATTERN.matcher(line).find() || PHONE_PATTERN.matcher(line).find()
                    || NON_CANDIDATE_LINE_WORDS.matcher(line).find()) {
                continue;
            }
            String[] words = line.split("\\s+");
            if (words.length >= 2 && words.length <= 4 && line.matches("^[A-Za-z][A-Za-z.'\\-\\s]{2,50}$")) {
                return line;
            }
        }
        return null;
    }

    private Map<Section, List<String>> partitionSections(List<String> lines) {
        Map<Section, List<String>> sections = new LinkedHashMap<>();
        Section current = Section.HEADER;

        for (String line : lines) {
            Section detectedHeading = detectHeading(line);
            if (detectedHeading != null) {
                current = detectedHeading;
                String inlineContent = stripHeadingPrefix(line);
                if (!inlineContent.isEmpty()) {
                    sections.computeIfAbsent(current, k -> new ArrayList<>()).add(inlineContent);
                }
                continue;
            }
            sections.computeIfAbsent(current, k -> new ArrayList<>()).add(line);
        }
        return sections;
    }

    private Section detectHeading(String line) {
        String lower = line.toLowerCase(Locale.ROOT).replaceAll("[:\\-|]+$", "").trim();
        if (lower.length() > 45) {
            return null;
        }
        if (lower.matches("^(?:career\\s+objective|professional\\s+summary|executive\\s+summary|summary|objective|profile)$")) {
            return Section.SUMMARY;
        }
        if (lower.matches("^(?:technical\\s+skills|core\\s+skills|key\\s+skills|skills|skills\\s*&\\s*tools)$")) {
            return Section.SKILLS;
        }
        if (lower.matches("^(?:work\\s+experience|professional\\s+experience|employment\\s+history|experience)$")) {
            return Section.EXPERIENCE;
        }
        if (lower.matches("^(?:education|academic\\s+background|academic\\s+qualifications)$")) {
            return Section.EDUCATION;
        }
        if (lower.matches("^(?:certifications?|licenses?\\s*&\\s*certifications?)$")) {
            return Section.CERTIFICATIONS;
        }
        if (lower.matches("^(?:projects|key\\s+projects|academic\\s+projects|personal\\s+projects)$")) {
            return Section.PROJECTS;
        }
        return null;
    }

    private String stripHeadingPrefix(String line) {
        int colonIdx = line.indexOf(':');
        if (colonIdx > 0 && colonIdx + 1 < line.length()) {
            return line.substring(colonIdx + 1).trim();
        }
        return "";
    }

    private void extractSkills(List<String> skillLines,
                               String fullText,
                               Set<String> allSkills,
                               Set<String> languages,
                               Set<String> frameworks,
                               Set<String> databases) {
        Map<String, String> deduped = new LinkedHashMap<>();

        for (String line : skillLines) {
            String content = line.replaceAll("^(?i)(?:programming\\s+languages|languages|frameworks|databases|tools|technical\\s+skills)\\s*:\\s*", "");
            String[] tokens = content.split("[,;|•/]+");
            for (String rawToken : tokens) {
                String token = rawToken.replaceAll("^[•\\-*\\s]+|[\\s.]+$", "").trim();
                if (token.isEmpty() || token.length() > 40) {
                    continue;
                }
                String key = token.toLowerCase(Locale.ROOT);
                deduped.putIfAbsent(key, token);
                classifySkillToken(key, token, languages, frameworks, databases);
            }
        }

        // Fallback scan against canonical tech keywords if no dedicated skills section existed
        if (deduped.isEmpty()) {
            String lowerFull = fullText.toLowerCase(Locale.ROOT);
            scanKnownTokens(KNOWN_LANGUAGES, lowerFull, languages, deduped);
            scanKnownTokens(KNOWN_FRAMEWORKS, lowerFull, frameworks, deduped);
            scanKnownTokens(KNOWN_DATABASES, lowerFull, databases, deduped);
        }

        allSkills.addAll(deduped.values());
    }

    private void scanKnownTokens(Set<String> catalog, String lowerFull, Set<String> bucket, Map<String, String> deduped) {
        for (String token : catalog) {
            Pattern p = Pattern.compile("(?<!\\w)" + Pattern.quote(token) + "(?!\\w)");
            if (p.matcher(lowerFull).find()) {
                deduped.putIfAbsent(token, token);
                bucket.add(token);
            }
        }
    }

    private void classifySkillToken(String key,
                                    String display,
                                    Set<String> languages,
                                    Set<String> frameworks,
                                    Set<String> databases) {
        if (KNOWN_LANGUAGES.contains(key)) {
            languages.add(display);
        } else if (KNOWN_FRAMEWORKS.contains(key)) {
            frameworks.add(display);
        } else if (KNOWN_DATABASES.contains(key)) {
            databases.add(display);
        }
    }

    private List<EducationEntry> parseEducation(List<String> lines) {
        List<EducationEntry> entries = new ArrayList<>();
        Pattern degreePattern = Pattern.compile(
                "(?i)\\b(B\\.?Tech|M\\.?Tech|B\\.?E\\.?|M\\.?E\\.?|B\\.?Sc|M\\.?Sc|BCA|MCA|BBA|MBA|Ph\\.?D|Bachelor(?:\\s+of\\s+[A-Za-z &]+)?|Master(?:\\s+of\\s+[A-Za-z &]+)?|High\\s+School|Diploma)\\b"
        );

        int i = 0;
        while (i < lines.size()) {
            String line = lines.get(i).replaceAll("^[•\\-*\\s]+", "").trim();
            if (line.isEmpty()) {
                i++;
                continue;
            }
            String combined = line;
            if (i + 1 < lines.size() && !degreePattern.matcher(lines.get(i + 1)).find()
                    && (lines.get(i + 1).toLowerCase(Locale.ROOT).contains("university")
                    || lines.get(i + 1).toLowerCase(Locale.ROOT).contains("college")
                    || lines.get(i + 1).toLowerCase(Locale.ROOT).contains("institute")
                    || YEAR_RANGE_PATTERN.matcher(lines.get(i + 1)).find()
                    || GRADE_PATTERN.matcher(lines.get(i + 1)).find())) {
                combined = line + " | " + lines.get(i + 1).replaceAll("^[•\\-*\\s]+", "").trim();
                i += 2;
            } else {
                i++;
            }

            String degree = null;
            Matcher dm = degreePattern.matcher(combined);
            if (dm.find()) {
                degree = dm.group(1).trim();
            }

            String startYear = null;
            String endYear = null;
            Matcher yrRange = YEAR_RANGE_PATTERN.matcher(combined);
            if (yrRange.find()) {
                startYear = yrRange.group(1);
                endYear = yrRange.group(2);
            } else {
                Matcher singleYr = SINGLE_YEAR_PATTERN.matcher(combined);
                if (singleYr.find()) {
                    endYear = singleYr.group(1);
                }
            }

            String grade = null;
            Matcher gm = GRADE_PATTERN.matcher(combined);
            if (gm.find()) {
                grade = gm.group(1) != null ? gm.group(1) : gm.group(2);
            }

            String institution = null;
            String[] parts = combined.split("\\s*[|,–-]\\s*");
            for (String part : parts) {
                String lower = part.toLowerCase(Locale.ROOT);
                if (lower.contains("university") || lower.contains("college")
                        || lower.contains("institute") || lower.contains("school") || lower.contains("academy")) {
                    institution = part.trim();
                    break;
                }
            }

            String fieldOfStudy = null;
            Matcher fieldMatcher = Pattern.compile("(?i)\\bin\\s+([A-Za-z][A-Za-z &]{2,45})(?=\\s*(?:,|\\||at|from|\\(|19|20|$))").matcher(combined);
            if (fieldMatcher.find()) {
                fieldOfStudy = fieldMatcher.group(1).trim();
            }

            if (degree != null || institution != null || endYear != null) {
                entries.add(new EducationEntry(institution, degree, fieldOfStudy, startYear, endYear, grade));
            }
        }
        return entries;
    }

    private List<WorkExperienceEntry> parseWorkExperience(List<String> lines) {
        List<WorkExperienceEntry> entries = new ArrayList<>();
        Pattern titleAtCompany = Pattern.compile(
                "^(?:[•\\-*]\\s*)?(.+?)\\s+(?:at|@|\\||-)\\s+(.+?)(?:\\s*\\(([^)]+)\\)|\\s+((?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec|\\d{4}).*(?:Present|Current|\\d{4})))?$",
                Pattern.CASE_INSENSITIVE
        );

        WorkExperienceEntry current = null;
        StringBuilder descBuilder = new StringBuilder();

        for (String rawLine : lines) {
            String line = rawLine.trim();
            boolean hasDates = YEAR_RANGE_PATTERN.matcher(line).find()
                    || line.toLowerCase(Locale.ROOT).contains("present");
            boolean isHeaderCandidate = (line.contains(" at ") || line.contains(" @ ") || line.contains(" | ")) && hasDates;

            if (isHeaderCandidate || (current == null && (line.contains(" at ") || line.contains(" | ")))) {
                if (current != null) {
                    entries.add(new WorkExperienceEntry(
                            current.company(), current.designation(), current.startDate(), current.endDate(),
                            descBuilder.isEmpty() ? null : descBuilder.toString().trim()
                    ));
                    descBuilder.setLength(0);
                }
                Matcher m = titleAtCompany.matcher(line);
                if (m.find()) {
                    String designation = m.group(1).trim();
                    String companyRaw = m.group(2).trim();
                    String dateRaw = m.group(3) != null ? m.group(3) : m.group(4);
                    String startDate = null;
                    String endDate = null;
                    if (dateRaw != null) {
                        String[] dParts = dateRaw.split("\\s*[-–to]+\\s*");
                        startDate = dParts[0].trim();
                        if (dParts.length > 1) {
                            endDate = dParts[1].trim();
                        }
                    } else {
                        Matcher yr = YEAR_RANGE_PATTERN.matcher(companyRaw);
                        if (yr.find()) {
                            startDate = yr.group(1);
                            endDate = yr.group(2);
                            companyRaw = companyRaw.substring(0, yr.start()).replaceAll("[,(\\s]+$", "").trim();
                        }
                    }
                    current = new WorkExperienceEntry(companyRaw, designation, startDate, endDate, null);
                    continue;
                }
            }

            if (current != null) {
                String cleanDesc = line.replaceAll("^[•\\-*\\s]+", "").trim();
                if (!cleanDesc.isEmpty()) {
                    if (!descBuilder.isEmpty()) {
                        descBuilder.append(" ");
                    }
                    descBuilder.append(cleanDesc);
                }
            }
        }

        if (current != null) {
            entries.add(new WorkExperienceEntry(
                    current.company(), current.designation(), current.startDate(), current.endDate(),
                    descBuilder.isEmpty() ? null : descBuilder.toString().trim()
            ));
        }

        return entries;
    }

    private List<String> parseListSection(List<String> lines) {
        List<String> items = new ArrayList<>();
        for (String line : lines) {
            String cleaned = line.replaceAll("^[•\\-*\\d.)\\s]+", "").trim();
            if (!cleaned.isEmpty()) {
                items.add(cleaned);
            }
        }
        return items;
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
