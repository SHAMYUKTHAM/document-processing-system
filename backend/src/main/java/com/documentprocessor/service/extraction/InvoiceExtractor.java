package com.documentprocessor.service.extraction;

import com.documentprocessor.dto.extraction.ExtractionResult;
import com.documentprocessor.dto.extraction.InvoiceData;
import com.documentprocessor.dto.extraction.InvoiceLineItem;
import com.documentprocessor.entity.DocumentType;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts structured header, monetary totals, and line items from invoice OCR text.
 * Never fabricates missing fields and rejects lookalikes (purchase orders, quotations, challans).
 */
@Component
public class InvoiceExtractor implements DocumentExtractor {

    private static final Pattern NON_INVOICE_LOOKALIKE = Pattern.compile(
            "\\b(?:purchase\\s+order|p\\.?o\\.?\\s*(?:no\\.?|number|#)|quotation|quote\\s*(?:no\\.?|number)|delivery\\s+challan|proforma\\s+estimate)\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern GENUINE_INVOICE_HEADER = Pattern.compile(
            "\\b(?:tax\\s+invoice|invoice\\s*(?:no\\.?|number|#|id))\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern INVOICE_NUMBER_PATTERN = Pattern.compile(
            "(?im)^(?:tax\\s+)?invoice\\s*(?:no\\.?|number|#|id)\\s*[:\\-#]?\\s*([A-Z0-9][A-Z0-9\\-/_.]{1,40})\\b"
    );
    private static final Pattern INVOICE_DATE_PATTERN = Pattern.compile(
            "(?im)^(?:invoice\\s+date|date\\s+of\\s+invoice|dated?)\\s*[:\\-]\\s*(.+)$"
    );
    private static final Pattern DUE_DATE_PATTERN = Pattern.compile(
            "(?im)^(?:due\\s+date|payment\\s+due(?:\\s+date)?)\\s*[:\\-]\\s*(.+)$"
    );
    private static final Pattern PAYMENT_TERMS_PATTERN = Pattern.compile(
            "(?im)^(?:payment\\s+terms|terms)\\s*[:\\-]\\s*(.+)$"
    );
    private static final Pattern VENDOR_TAX_ID_PATTERN = Pattern.compile(
            "(?im)^(?:gstin|gst\\s*(?:no\\.?|number|id)|tax\\s*id|vat\\s*(?:no\\.?|number|id)|tin)\\s*[:\\-]\\s*([A-Z0-9\\-]{5,30})\\b"
    );
    private static final Pattern LABELED_VENDOR_PATTERN = Pattern.compile(
            "(?im)^(?:vendor(?:\\s+name)?|from|seller|supplier|billed\\s+by)\\s*[:\\-]\\s*(.+)$"
    );
    private static final Pattern LABELED_CUSTOMER_PATTERN = Pattern.compile(
            "(?im)^(?:bill\\s+to|billed\\s+to|customer(?:\\s+name)?|buyer|client)\\s*[:\\-]\\s*(.*)$"
    );

    private static final Pattern SUBTOTAL_PATTERN = Pattern.compile(
            "(?im)^(?:sub\\s*-?\\s*total|taxable\\s+(?:value|amount))\\s*[:\\-]\\s*(.+)$"
    );
    private static final Pattern TAX_AMOUNT_PATTERN = Pattern.compile(
            "(?im)^(?:total\\s+tax|tax\\s+amount|(?:cgst|sgst|igst|gst|vat|tax)(?:\\s*\\([^)]*\\)|\\s+[0-9]+(?:\\.[0-9]+)?%)?)\\s*[:\\-]\\s*(.+)$"
    );
    private static final Pattern TOTAL_AMOUNT_PATTERN = Pattern.compile(
            "(?im)^(?:grand\\s+total|total\\s+amount|invoice\\s+total|amount\\s+due|balance\\s+due|net\\s+payable|total\\s+payable)\\s*[:\\-]\\s*(.+)$"
    );
    private static final Pattern GENERIC_TOTAL_LINE_PATTERN = Pattern.compile(
            "(?im)^total\\s*[:\\-]\\s*([₹$€£A-Za-z .]*[0-9][0-9,]*(?:\\.[0-9]{1,2})?)$"
    );

    private static final Pattern LINE_ITEM_FOUR_COL = Pattern.compile(
            "^(.+?)\\s+(\\d+(?:\\.\\d+)?)\\s+[₹$€£]?(\\d[\\d,]*(?:\\.\\d{1,2})?)\\s+[₹$€£]?(\\d[\\d,]*(?:\\.\\d{1,2})?)$"
    );
    private static final Pattern MONEY_TOKEN = Pattern.compile(
            "(?:USD|EUR|GBP|INR|AUD|CAD|SGD|AED|Rs\\.?|[₹$€£])?\\s*(\\d[\\d,]*(?:\\.\\d{1,4})?)",
            Pattern.CASE_INSENSITIVE
    );

    private final ExtractionValidationService validationService;

    public InvoiceExtractor(ExtractionValidationService validationService) {
        this.validationService = validationService;
    }

    @Override
    public DocumentType supportedType() {
        return DocumentType.INVOICE;
    }

    @Override
    public ExtractionResult extract(String ocrText) {
        List<String> warnings = new ArrayList<>();
        List<String> lines = OcrTextHelper.toCleanLines(ocrText);

        if (lines.isEmpty()) {
            warnings.add("OCR text is empty");
            return validationService.finalizeInvoiceExtraction(
                    emptyInvoice(null), warnings, true);
        }

        String joinedText = String.join("\n", lines);
        if (NON_INVOICE_LOOKALIKE.matcher(joinedText).find()
                && !GENUINE_INVOICE_HEADER.matcher(joinedText).find()) {
            warnings.add("Document appears to be a Purchase Order, Quotation, or Delivery Challan rather than an Invoice");
            return validationService.finalizeInvoiceExtraction(
                    emptyInvoice(OcrTextHelper.detectCurrency(joinedText)), warnings, true);
        }

        String invoiceNumber = matchFirstGroup(INVOICE_NUMBER_PATTERN, joinedText);
        String rawInvoiceDate = matchFirstGroup(INVOICE_DATE_PATTERN, joinedText);
        String invoiceDate = OcrTextHelper.parseIsoDate(rawInvoiceDate, "invoiceDate", warnings);

        String rawDueDate = matchFirstGroup(DUE_DATE_PATTERN, joinedText);
        String dueDate = OcrTextHelper.parseIsoDate(rawDueDate, "dueDate", warnings);

        String paymentTerms = matchFirstGroup(PAYMENT_TERMS_PATTERN, joinedText);
        String vendorTaxId = matchFirstGroup(VENDOR_TAX_ID_PATTERN, joinedText);
        String currency = OcrTextHelper.detectCurrency(joinedText);

        String vendorName = matchFirstGroup(LABELED_VENDOR_PATTERN, joinedText);
        String vendorAddress = extractAddressBlock(lines, LABELED_VENDOR_PATTERN);

        if (vendorName == null) {
            vendorName = inferTopVendorName(lines);
        }

        String customerName = null;
        String customerAddress = null;
        for (int i = 0; i < lines.size(); i++) {
            Matcher m = LABELED_CUSTOMER_PATTERN.matcher(lines.get(i));
            if (m.find()) {
                String inline = m.group(1).trim();
                List<String> block = collectFollowingAddressLines(lines, i + 1);
                if (!inline.isEmpty()) {
                    customerName = inline;
                    if (!block.isEmpty()) {
                        customerAddress = String.join(", ", block);
                    }
                } else if (!block.isEmpty()) {
                    customerName = block.get(0);
                    if (block.size() > 1) {
                        customerAddress = String.join(", ", block.subList(1, block.size()));
                    }
                }
                break;
            }
        }

        BigDecimal subtotal = extractSingleAmount(SUBTOTAL_PATTERN, joinedText);
        BigDecimal taxAmount = extractTaxAmount(lines);
        BigDecimal totalAmount = extractTotalAmount(joinedText, warnings);
        List<InvoiceLineItem> lineItems = extractLineItems(lines);

        InvoiceData data = new InvoiceData(
                invoiceNumber,
                invoiceDate,
                dueDate,
                vendorName,
                vendorAddress,
                vendorTaxId,
                customerName,
                customerAddress,
                currency,
                subtotal,
                taxAmount,
                totalAmount,
                paymentTerms,
                lineItems
        );

        return validationService.finalizeInvoiceExtraction(data, warnings, false);
    }

    private InvoiceData emptyInvoice(String currency) {
        return new InvoiceData(
                null, null, null, null, null, null, null, null,
                currency, null, null, null, null, List.of()
        );
    }

    private String matchFirstGroup(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        if (m.find()) {
            String value = m.group(1).trim();
            return value.isEmpty() ? null : value;
        }
        return null;
    }

    private String inferTopVendorName(List<String> lines) {
        int limit = Math.min(lines.size(), 4);
        for (int i = 0; i < limit; i++) {
            String line = lines.get(i);
            String lower = line.toLowerCase(Locale.ROOT);
            if (lower.contains("invoice") || lower.contains("bill to") || lower.contains("ship to")
                    || lower.contains("date") || lower.contains("gstin") || lower.contains("tax id")
                    || lower.contains("subtotal") || lower.contains("total")) {
                continue;
            }
            if (line.length() >= 3 && line.length() <= 80 && line.matches(".*[A-Za-z]{2,}.*")) {
                return line;
            }
        }
        return null;
    }

    private String extractAddressBlock(List<String> lines, Pattern startPattern) {
        for (int i = 0; i < lines.size(); i++) {
            if (startPattern.matcher(lines.get(i)).find()) {
                List<String> block = collectFollowingAddressLines(lines, i + 1);
                return block.isEmpty() ? null : String.join(", ", block);
            }
        }
        return null;
    }

    private List<String> collectFollowingAddressLines(List<String> lines, int startIndex) {
        List<String> collected = new ArrayList<>();
        for (int i = startIndex; i < lines.size() && collected.size() < 3; i++) {
            String line = lines.get(i);
            String lower = line.toLowerCase(Locale.ROOT);
            if (lower.startsWith("invoice") || lower.startsWith("bill to") || lower.startsWith("ship to")
                    || lower.startsWith("due date") || lower.startsWith("payment") || lower.startsWith("gstin")
                    || lower.startsWith("tax id") || lower.startsWith("subtotal") || lower.startsWith("total")
                    || lower.startsWith("description") || lower.startsWith("item")) {
                break;
            }
            collected.add(line);
        }
        return collected;
    }

    private BigDecimal extractSingleAmount(Pattern linePattern, String text) {
        Matcher lineMatcher = linePattern.matcher(text);
        if (!lineMatcher.find()) {
            return null;
        }
        return parseLastMoneyToken(lineMatcher.group(1));
    }

    private BigDecimal extractTaxAmount(List<String> lines) {
        BigDecimal explicitTotalTax = null;
        BigDecimal summedTaxComponents = BigDecimal.ZERO;
        int componentCount = 0;

        for (String line : lines) {
            Matcher m = TAX_AMOUNT_PATTERN.matcher(line);
            if (!m.find()) {
                continue;
            }
            String lower = line.toLowerCase(Locale.ROOT);
            BigDecimal amount = parseLastMoneyToken(m.group(1));
            if (amount == null) {
                continue;
            }
            // Skip pure percentage text without monetary value (e.g. "GST: 18%")
            if (m.group(1).trim().endsWith("%") && !m.group(1).contains(" ")) {
                continue;
            }
            if (lower.startsWith("total tax") || lower.startsWith("tax amount")) {
                explicitTotalTax = amount;
            } else if (lower.startsWith("cgst") || lower.startsWith("sgst") || lower.startsWith("igst")) {
                summedTaxComponents = summedTaxComponents.add(amount);
                componentCount++;
            } else if (explicitTotalTax == null) {
                explicitTotalTax = amount;
            }
        }

        if (componentCount > 0) {
            return summedTaxComponents;
        }
        return explicitTotalTax;
    }

    private BigDecimal extractTotalAmount(String text, List<String> warnings) {
        Set<BigDecimal> distinctStrongTotals = new LinkedHashSet<>();
        Matcher strongMatcher = TOTAL_AMOUNT_PATTERN.matcher(text);
        while (strongMatcher.find()) {
            BigDecimal parsed = parseLastMoneyToken(strongMatcher.group(1));
            if (parsed != null) {
                distinctStrongTotals.add(parsed);
            }
        }

        if (distinctStrongTotals.size() > 1) {
            warnings.add("Conflicting invoice total amounts found: " + distinctStrongTotals);
            return null;
        }
        if (distinctStrongTotals.size() == 1) {
            return distinctStrongTotals.iterator().next();
        }

        Matcher genericMatcher = GENERIC_TOTAL_LINE_PATTERN.matcher(text);
        BigDecimal lastGeneric = null;
        while (genericMatcher.find()) {
            BigDecimal parsed = parseLastMoneyToken(genericMatcher.group(1));
            if (parsed != null) {
                lastGeneric = parsed;
            }
        }
        return lastGeneric;
    }

    private BigDecimal parseLastMoneyToken(String segment) {
        if (segment == null || segment.isBlank()) {
            return null;
        }
        String trimmed = segment.trim();
        if (trimmed.matches("^[0-9]+(?:\\.[0-9]+)?%$")) {
            return null;
        }
        Matcher m = MONEY_TOKEN.matcher(trimmed);
        BigDecimal last = null;
        while (m.find()) {
            int endIdx = m.end();
            if (endIdx < trimmed.length() && trimmed.charAt(endIdx) == '%') {
                continue;
            }
            BigDecimal parsed = OcrTextHelper.parseAmount(m.group(1));
            if (parsed != null) {
                last = parsed;
            }
        }
        return last;
    }

    private List<InvoiceLineItem> extractLineItems(List<String> lines) {
        List<InvoiceLineItem> items = new ArrayList<>();
        boolean inItemsSection = false;

        for (String line : lines) {
            String lower = line.toLowerCase(Locale.ROOT);
            if ((lower.contains("description") || lower.contains("item"))
                    && (lower.contains("qty") || lower.contains("quantity"))
                    && (lower.contains("price") || lower.contains("rate") || lower.contains("amount"))) {
                inItemsSection = true;
                continue;
            }
            if (inItemsSection && (lower.startsWith("subtotal") || lower.startsWith("sub total")
                    || lower.startsWith("grand total") || lower.startsWith("total amount")
                    || lower.startsWith("tax amount") || lower.startsWith("payment"))) {
                break;
            }

            if (inItemsSection || (!lower.contains("invoice") && !lower.contains("date"))) {
                Matcher m = LINE_ITEM_FOUR_COL.matcher(line);
                if (m.find()) {
                    String desc = m.group(1).trim();
                    BigDecimal qty = OcrTextHelper.parseAmount(m.group(2));
                    BigDecimal unitPrice = OcrTextHelper.parseAmount(m.group(3));
                    BigDecimal amount = OcrTextHelper.parseAmount(m.group(4));
                    if (!desc.isEmpty() && qty != null && unitPrice != null && amount != null) {
                        items.add(new InvoiceLineItem(desc, qty, unitPrice, amount));
                    }
                }
            }
        }
        return items;
    }
}
