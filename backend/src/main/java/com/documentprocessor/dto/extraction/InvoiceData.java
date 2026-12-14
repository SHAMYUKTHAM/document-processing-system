package com.documentprocessor.dto.extraction;

import java.math.BigDecimal;
import java.util.List;

public record InvoiceData(
        String invoiceNumber,
        String invoiceDate,
        String dueDate,
        String vendorName,
        String vendorAddress,
        String vendorTaxId,
        String customerName,
        String customerAddress,
        String currency,
        BigDecimal subtotal,
        BigDecimal taxAmount,
        BigDecimal totalAmount,
        String paymentTerms,
        List<InvoiceLineItem> lineItems
) {
    public InvoiceData {
        lineItems = lineItems != null ? List.copyOf(lineItems) : List.of();
    }
}
