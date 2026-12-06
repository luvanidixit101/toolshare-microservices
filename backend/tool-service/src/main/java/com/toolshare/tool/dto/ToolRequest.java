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
        @NotBlank(message = "Please enter the tool name.") @Size(max = 140) String name,
        @NotBlank(message = "Please select a tool category.") @Size(max = 80) String category,
        @NotBlank(message = "Please provide a description of your tool.") @Size(max = 3000) String description,
        @NotNull(message = "Please select the tool condition.") ToolCondition condition,
        @NotNull(message = "Please enter the rental price.") @DecimalMin(value = "0.01", message = "Please enter a valid rental price greater than zero.") BigDecimal pricePerDay,
        @NotNull(message = "Please enter the security deposit.") @DecimalMin(value = "0.00", message = "Security deposit cannot be negative.") BigDecimal securityDeposit,
        @NotBlank(message = "Please select the tool's location.") @Size(max = 160) String location,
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

