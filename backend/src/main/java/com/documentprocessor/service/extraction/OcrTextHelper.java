package com.documentprocessor.service.extraction;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.Month;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shared OCR text normalization, ISO date parsing (with ambiguity detection),
 * BigDecimal monetary parsing, and currency detection utilities.
 */
public final class OcrTextHelper {

    private static final Pattern ISO_YMD_PATTERN =
            Pattern.compile("\\b(\\d{4})[-/](\\d{1,2})[-/](\\d{1,2})\\b");

    private static final Pattern NUMERIC_DATE_PATTERN =
            Pattern.compile("\\b(\\d{1,2})[-/.](\\d{1,2})[-/.](\\d{4})\\b");

    private static final Pattern DMY_MONTH_NAME_PATTERN =
            Pattern.compile("\\b(\\d{1,2})[\\s-]+([A-Za-z]{3,9})[,\\s-]+(\\d{4})\\b");

    private static final Pattern MDY_MONTH_NAME_PATTERN =
            Pattern.compile("\\b([A-Za-z]{3,9})\\s+(\\d{1,2})(?:st|nd|rd|th)?[,\\s]+(\\d{4})\\b");

    private static final Pattern CURRENCY_CODE_PATTERN =
            Pattern.compile("\\b(USD|EUR|GBP|INR|AUD|CAD|SGD|AED|JPY)\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern RS_SYMBOL_PATTERN =
            Pattern.compile("(?:₹|\\bRs\\.?\\b)", Pattern.CASE_INSENSITIVE);

    private static final Map<String, Month> MONTH_MAP = Map.ofEntries(
            Map.entry("jan", Month.JANUARY), Map.entry("january", Month.JANUARY),
            Map.entry("feb", Month.FEBRUARY), Map.entry("february", Month.FEBRUARY),
            Map.entry("mar", Month.MARCH), Map.entry("march", Month.MARCH),
            Map.entry("apr", Month.APRIL), Map.entry("april", Month.APRIL),
            Map.entry("may", Month.MAY),
            Map.entry("jun", Month.JUNE), Map.entry("june", Month.JUNE),
            Map.entry("jul", Month.JULY), Map.entry("july", Month.JULY),
            Map.entry("aug", Month.AUGUST), Map.entry("august", Month.AUGUST),
            Map.entry("sep", Month.SEPTEMBER), Map.entry("sept", Month.SEPTEMBER), Map.entry("september", Month.SEPTEMBER),
            Map.entry("oct", Month.OCTOBER), Map.entry("october", Month.OCTOBER),
            Map.entry("nov", Month.NOVEMBER), Map.entry("november", Month.NOVEMBER),
            Map.entry("dec", Month.DECEMBER), Map.entry("december", Month.DECEMBER)
    );

    private OcrTextHelper() {
    }

    public static List<String> toCleanLines(String ocrText) {
        if (ocrText == null || ocrText.isBlank()) {
            return List.of();
        }
        String normalized = ocrText.replace("\r\n", "\n").replace("\r", "\n");
        String[] rawLines = normalized.split("\n");
        List<String> lines = new ArrayList<>();
        for (String line : rawLines) {
            String trimmed = line.replaceAll("[\\t\\x0B\\f]+", " ").replaceAll(" +", " ").trim();
            if (!trimmed.isEmpty()) {
                lines.add(trimmed);
            }
        }
        return lines;
    }

    public static String normalizeSpaces(String text) {
        if (text == null) {
            return "";
        }
        return text.replaceAll("\\s+", " ").trim();
    }

    /**
     * Parses unambiguous dates into ISO-8601 YYYY-MM-DD format.
     * Records a warning and returns null for ambiguous numeric dates (e.g. 03/04/2026).
     */
    public static String parseIsoDate(String candidate, String fieldName, List<String> warnings) {
        if (candidate == null || candidate.isBlank()) {
            return null;
        }
        String text = candidate.trim();

        Matcher iso = ISO_YMD_PATTERN.matcher(text);
        if (iso.find()) {
            return tryFormatIso(
                    Integer.parseInt(iso.group(1)),
                    Integer.parseInt(iso.group(2)),
                    Integer.parseInt(iso.group(3)),
                    iso.group(0),
                    fieldName,
                    warnings
            );
        }

        Matcher dmyName = DMY_MONTH_NAME_PATTERN.matcher(text);
        if (dmyName.find()) {
            Month month = MONTH_MAP.get(dmyName.group(2).toLowerCase(Locale.ROOT));
            if (month != null) {
                return tryFormatIso(
                        Integer.parseInt(dmyName.group(3)),
                        month.getValue(),
                        Integer.parseInt(dmyName.group(1)),
                        dmyName.group(0),
                        fieldName,
                        warnings
                );
            }
        }

        Matcher mdyName = MDY_MONTH_NAME_PATTERN.matcher(text);
        if (mdyName.find()) {
            Month month = MONTH_MAP.get(mdyName.group(1).toLowerCase(Locale.ROOT));
            if (month != null) {
                return tryFormatIso(
                        Integer.parseInt(mdyName.group(3)),
                        month.getValue(),
                        Integer.parseInt(mdyName.group(2)),
                        mdyName.group(0),
                        fieldName,
                        warnings
                );
            }
        }

        Matcher num = NUMERIC_DATE_PATTERN.matcher(text);
        if (num.find()) {
            int first = Integer.parseInt(num.group(1));
            int second = Integer.parseInt(num.group(2));
            int year = Integer.parseInt(num.group(3));

            if (first > 12 && second <= 12) {
                return tryFormatIso(year, second, first, num.group(0), fieldName, warnings);
            }
            if (second > 12 && first <= 12) {
                return tryFormatIso(year, first, second, num.group(0), fieldName, warnings);
            }
            if (first == second && first >= 1 && first <= 12) {
                return tryFormatIso(year, first, second, num.group(0), fieldName, warnings);
            }
            if (warnings != null) {
                warnings.add("Ambiguous date format '" + num.group(0) + "' for " + fieldName
                        + " (cannot distinguish DD/MM vs MM/DD)");
            }
            return null;
        }

        return null;
    }

    private static String tryFormatIso(int year, int month, int day,
                                       String rawToken, String fieldName, List<String> warnings) {
        try {
            return LocalDate.of(year, month, day).toString();
        } catch (DateTimeException e) {
            if (warnings != null) {
                warnings.add("Invalid date value '" + rawToken + "' for " + fieldName);
            }
            return null;
        }
    }

    /**
     * Parses a monetary/numeric token into BigDecimal without losing decimal precision.
     */
    public static BigDecimal parseAmount(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String cleaned = raw
                .replaceAll("(?i)\\b(?:USD|EUR|GBP|INR|AUD|CAD|SGD|AED|JPY|Rs\\.?)\\b", "")
                .replaceAll("[₹$€£,\\s]", "")
                .trim();
        if (!cleaned.matches("^-?\\d+(?:\\.\\d+)?$")) {
            return null;
        }
        try {
            return new BigDecimal(cleaned);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Detects explicit currency codes or symbols in text; returns null when none is explicit.
     */
    public static String detectCurrency(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        Matcher codeMatcher = CURRENCY_CODE_PATTERN.matcher(text);
        if (codeMatcher.find()) {
            return codeMatcher.group(1).toUpperCase(Locale.ROOT);
        }
        if (RS_SYMBOL_PATTERN.matcher(text).find()) {
            return "INR";
        }
        if (text.contains("$")) {
            return "USD";
        }
        if (text.contains("€")) {
            return "EUR";
        }
        if (text.contains("£")) {
            return "GBP";
        }
        return null;
    }
}
