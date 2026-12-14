package com.documentprocessor.service.extraction;

import com.documentprocessor.dto.extraction.ExtractionResult;
import com.documentprocessor.entity.DocumentType;
import com.documentprocessor.entity.ExtractionStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class InvoiceExtractorTest {

    private InvoiceExtractor extractor;

    @BeforeEach
    void setUp() {
        extractor = new InvoiceExtractor(new ExtractionValidationService(new ObjectMapper()));
    }

    @Test
    void extractsValidInvoiceWithAllMajorFieldsAndLineItems() {
        String ocr = """
                Acme Cloud Services Ltd
                GSTIN: 29ABCDE1234F1Z5
                TAX INVOICE
                Invoice Number: INV-2026-101
                Invoice Date: 01 Dec 2026
                Due Date: 2026-12-31
                Payment Terms: Net 30 Days
                Bill To:
                Global Logistics Pvt Ltd
                42 MG Road, Bengaluru
                Description Qty Price Amount
                Cloud Storage 2 $150.00 $300.00
                API Processing 10 $20.00 $200.00
                Subtotal: $500.00
                Tax Amount: $50.00
                Grand Total: $550.00
                """;

        ExtractionResult result = extractor.extract(ocr);

        assertEquals(DocumentType.INVOICE, result.documentType());
        assertEquals(ExtractionStatus.COMPLETED, result.extractionStatus());
        assertFalse(result.requiresManualReview());
        assertEquals("INV-2026-101", result.extractedData().get("invoiceNumber"));
        assertEquals("2026-12-01", result.extractedData().get("invoiceDate"));
        assertEquals("2026-12-31", result.extractedData().get("dueDate"));
        assertEquals("Acme Cloud Services Ltd", result.extractedData().get("vendorName"));
        assertEquals("29ABCDE1234F1Z5", result.extractedData().get("vendorTaxId"));
        assertEquals("Global Logistics Pvt Ltd", result.extractedData().get("customerName"));
        assertEquals("USD", result.extractedData().get("currency"));
        assertEquals("Net 30 Days", result.extractedData().get("paymentTerms"));
        assertEquals(0, new java.math.BigDecimal("550.00").compareTo(
                new java.math.BigDecimal(String.valueOf(result.extractedData().get("totalAmount")))));

        @SuppressWarnings("unchecked")
        List<?> lineItems = (List<?>) result.extractedData().get("lineItems");
        assertEquals(2, lineItems.size());
        assertTrue(result.validationWarnings().isEmpty());
    }

    @Test
    void handlesInvoiceWithMissingOptionalFields() {
        String ocr = """
                Vendor: Northstar Supplies
                Tax Invoice
                Invoice Number: NS-778
                Invoice Date: 2026-11-15
                Total Amount: EUR 240.50
                """;

        ExtractionResult result = extractor.extract(ocr);

        assertEquals(ExtractionStatus.COMPLETED, result.extractionStatus());
        assertFalse(result.requiresManualReview());
        assertEquals("NS-778", result.extractedData().get("invoiceNumber"));
        assertEquals("EUR", result.extractedData().get("currency"));
        assertNull(result.extractedData().get("dueDate"));
        assertNull(result.extractedData().get("customerName"));
        assertNull(result.extractedData().get("subtotal"));
    }

    @Test
    void detectsMultipleConflictingTotals() {
        String ocr = """
                Vendor: Beta Tech
                Tax Invoice
                Invoice Number: BT-50
                Invoice Date: 2026-10-10
                Subtotal: $100.00
                Amount Due: $118.00
                Grand Total: $250.00
                """;

        ExtractionResult result = extractor.extract(ocr);

        assertEquals(ExtractionStatus.NEEDS_REVIEW, result.extractionStatus());
        assertTrue(result.requiresManualReview());
        assertNull(result.extractedData().get("totalAmount"));
        assertTrue(result.validationWarnings().stream().anyMatch(w -> w.contains("Conflicting invoice total")));
    }

    @Test
    void flagsAmbiguousInvoiceDateInsteadOfGuessing() {
        String ocr = """
                Vendor: Horizon Corp
                Tax Invoice
                Invoice Number: HZ-22
                Invoice Date: 03/04/2026
                Grand Total: USD 120.00
                """;

        ExtractionResult result = extractor.extract(ocr);

        assertNull(result.extractedData().get("invoiceDate"));
        assertTrue(result.missingFields().contains("invoiceDate"));
        assertTrue(result.validationWarnings().stream().anyMatch(w -> w.contains("Ambiguous date format")));
        assertEquals(ExtractionStatus.PARTIAL, result.extractionStatus());
    }

    @Test
    void rejectsPurchaseOrderResemblingInvoice() {
        String ocr = """
                PURCHASE ORDER
                PO Number: PO-2026-88
                Vendor: Apex Hardware
                Bill To: DocFlow Corp
                Subtotal: $1000.00
                Total Amount: $1180.00
                Payment Due: Net 15
                """;

        ExtractionResult result = extractor.extract(ocr);

        assertEquals(ExtractionStatus.NEEDS_REVIEW, result.extractionStatus());
        assertTrue(result.requiresManualReview());
        assertNull(result.extractedData().get("totalAmount"));
        assertTrue(result.validationWarnings().stream().anyMatch(w -> w.contains("Purchase Order")));
    }

    @Test
    void flagsMissingTotalOrArithmeticMismatchForReview() {
        String missingTotal = """
                Vendor: Simple LLC
                Tax Invoice
                Invoice Number: SMP-1
                Invoice Date: 2026-12-01
                Subtotal: USD 400.00
                Tax Amount: USD 40.00
                """;

        ExtractionResult missingRes = extractor.extract(missingTotal);
        assertEquals(ExtractionStatus.NEEDS_REVIEW, missingRes.extractionStatus());
        assertTrue(missingRes.requiresManualReview());
        assertTrue(missingRes.missingFields().contains("totalAmount"));

        String mismatch = """
                Vendor: Simple LLC
                Tax Invoice
                Invoice Number: SMP-2
                Invoice Date: 2026-12-01
                Subtotal: USD 400.00
                Tax Amount: USD 40.00
                Grand Total: USD 500.00
                """;

        ExtractionResult mismatchRes = extractor.extract(mismatch);
        assertEquals(ExtractionStatus.NEEDS_REVIEW, mismatchRes.extractionStatus());
        assertTrue(mismatchRes.requiresManualReview());
        assertTrue(mismatchRes.validationWarnings().stream().anyMatch(w -> w.contains("arithmetic mismatch")));
    }
}
