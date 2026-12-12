package com.smartbill.product.service;

import com.smartbill.common.dto.PaginatedResponse;
import com.smartbill.product.web.dto.ProductDtos;

import java.util.List;
import java.util.UUID;

/** Product catalogue operations behind {@code /api/v1/products}. */
public interface ProductService {

    ProductDtos.ProductResponse create(ProductDtos.ProductRequest request);

    PaginatedResponse<ProductDtos.ProductResponse> list(String q, UUID categoryId, UUID brandId, String status,
                                                       List<String> sort, int page, int size);

    ProductDtos.ProductResponse get(UUID id);

    ProductDtos.ProductResponse update(UUID id, ProductDtos.ProductRequest request);

    /** Archives the product (soft delete). */
    ProductDtos.ProductResponse archive(UUID id);

    ProductDtos.ProductResponse changeStatus(UUID id, String status);

    /** POS search over active products: name fragment, SKU prefix, exact SKU or barcode. */
    PaginatedResponse<ProductDtos.ProductResponse> search(String q, int page, int size);

    ProductDtos.ProductResponse byBarcode(String barcode);

    ProductDtos.ProductResponse bySku(String sku);

    /** Internal: snapshots of several products of the X-Tenant-Id tenant (billing price snapshots). */
    ProductDtos.BatchResponse batch(List<String> ids);
}
