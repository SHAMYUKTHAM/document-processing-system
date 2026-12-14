package com.documentprocessor.dto.extraction;

import java.math.BigDecimal;
import java.util.List;

public record InvoiceLineItem(
        String description,
        BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal amount
) {}
