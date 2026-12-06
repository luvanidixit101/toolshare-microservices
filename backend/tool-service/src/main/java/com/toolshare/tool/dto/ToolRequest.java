package com.toolshare.tool.dto;

import com.toolshare.tool.model.ToolCondition;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record ToolRequest(
        @NotBlank @Size(max = 140) String name,
        @NotBlank @Size(max = 80) String category,
        @NotBlank @Size(max = 3000) String description,
        @NotNull ToolCondition condition,
        @NotNull @DecimalMin("0.00") BigDecimal pricePerDay,
        @NotNull @DecimalMin("0.00") BigDecimal securityDeposit,
        @NotBlank @Size(max = 160) String location,
        @Size(max = 100) String city,
        @Size(max = 100) String state,
        @Size(max = 20) String pincode,
        @Size(max = 300) String address,
        @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
        @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude,
        Boolean available,
        Map<String, String> specifications,
        List<String> images
) {
}

