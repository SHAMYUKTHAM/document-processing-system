package com.documentprocessor.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TextractNotification(
        @JsonProperty("JobId") String jobId,
        @JsonProperty("Status") String status,
        @JsonProperty("API") String api,
        @JsonProperty("StatusMessage") String statusMessage,
        @JsonProperty("Timestamp") Long timestamp
) {}
