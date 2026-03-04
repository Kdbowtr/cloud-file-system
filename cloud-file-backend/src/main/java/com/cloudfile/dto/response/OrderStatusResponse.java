package com.cloudfile.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderStatusResponse {

    private String status;

    private Long orderId;

    private BigDecimal amount;

    private LocalDateTime createdAt;

    private LocalDateTime paidAt;
}