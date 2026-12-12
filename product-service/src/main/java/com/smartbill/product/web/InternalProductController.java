package com.smartbill.product.web;

import com.smartbill.common.dto.ApiResponse;
import com.smartbill.product.service.ProductService;
import com.smartbill.product.web.dto.ProductDtos;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Backend-only (service token; tenant in X-Tenant-Id): product snapshots for billing and inventory. */
@RestController
@RequestMapping("/internal/v1/products")
public class InternalProductController {

    private final ProductService products;

    public InternalProductController(ProductService products) {
        this.products = products;
    }

    /** Up to 200 IDs; IDs of other tenants or unknown products are returned in {@code missing}. */
    @PostMapping("/batch")
    public ApiResponse<ProductDtos.BatchResponse> batch(@Valid @RequestBody ProductDtos.BatchRequest request) {
        return ApiResponse.success(products.batch(request.ids()));
    }
}
