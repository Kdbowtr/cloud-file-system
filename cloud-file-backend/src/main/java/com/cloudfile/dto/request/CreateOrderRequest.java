package com.cloudfile.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateOrderRequest {

    @NotBlank(message = "套餐ID不能为空")
    private String packageId;

    @NotBlank(message = "订单类型不能为空")
    private String type; // vip, storage

    @NotBlank(message = "支付方式不能为空")
    private String paymentMethod; // alipay, wechat

    @NotNull(message = "支付金额不能为空")
    @Positive(message = "支付金额必须大于0")
    private BigDecimal amount;
}