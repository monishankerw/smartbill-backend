package com.smartbill.product.mapper;

import com.smartbill.common.util.DateTimeUtils;
import com.smartbill.product.domain.Brand;
import com.smartbill.product.domain.Category;
import com.smartbill.product.domain.Product;
import com.smartbill.product.domain.ProductImage;
import com.smartbill.product.domain.Unit;
import com.smartbill.product.service.ProductPricing;
import com.smartbill.product.web.dto.ProductDtos;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/** Entity ↔ DTO conversion for the product catalogue. */
@Component
public class ProductMapper {

    public ProductDtos.ProductResponse toResponse(Product p, Category category, Brand brand, Unit unit,
                                                  List<ProductImage> images) {
        return new ProductDtos.ProductResponse(p.getId().toString(), p.getName(), p.getSku(), p.getBarcode(),
                p.getDescription(), str(p.getCategoryId()), category == null ? null : category.getName(),
                str(p.getBrandId()), brand == null ? null : brand.getName(), str(p.getUnitId()),
                unit == null ? null : unit.getCode(), unit != null && unit.isAllowDecimal(), p.getHsnCode(),
                p.getGstRate(), p.getCessRate(), p.getMrp(), p.getPurchasePrice(), p.getSellingPrice(),
                p.isPriceIncludesTax(), taxable(p), p.isTrackInventory(), p.getReorderLevel(), p.getStatus().name(),
                images.stream().map(i -> toImage(p.getId(), i)).toList(), p.getCreatedAt(), p.getUpdatedAt());
    }

    public ProductDtos.ProductSnapshot toSnapshot(Product p, Unit unit) {
        return new ProductDtos.ProductSnapshot(p.getId().toString(), p.getTenantId(), p.getName(), p.getSku(),
                p.getBarcode(), p.getHsnCode(), p.getGstRate(), p.getCessRate(), p.getMrp(), p.getPurchasePrice(),
                p.getSellingPrice(), p.isPriceIncludesTax(), taxable(p), str(p.getUnitId()),
                unit == null ? null : unit.getCode(), unit != null && unit.isAllowDecimal(), p.isTrackInventory(),
                p.getReorderLevel(), str(p.getCategoryId()), str(p.getBrandId()), p.getStatus().name(),
                DateTimeUtils.nowUtc());
    }

    public ProductDtos.ImageResponse toImage(UUID productId, ProductImage image) {
        return new ProductDtos.ImageResponse(image.getId().toString(), image.getFileName(), image.getContentType(),
                image.getSizeBytes(), "/api/v1/products/" + productId + "/images/" + image.getId());
    }

    public ProductDtos.CategoryResponse toResponse(Category c, int depth) {
        return new ProductDtos.CategoryResponse(c.getId().toString(), c.getName(), str(c.getParentId()),
                c.getDescription(), c.getStatus().name(), depth, c.getCreatedAt(), c.getUpdatedAt());
    }

    public ProductDtos.BrandResponse toResponse(Brand b) {
        return new ProductDtos.BrandResponse(b.getId().toString(), b.getName(), b.getDescription(), b.getStatus().name(),
                b.getCreatedAt(), b.getUpdatedAt());
    }

    public ProductDtos.UnitResponse toResponse(Unit u) {
        return new ProductDtos.UnitResponse(u.getId().toString(), u.getCode(), u.getName(), u.isAllowDecimal(),
                u.getStatus().name(), u.getCreatedAt(), u.getUpdatedAt());
    }

    private static java.math.BigDecimal taxable(Product p) {
        return ProductPricing.taxableUnitPrice(p.getSellingPrice(), p.isPriceIncludesTax(), p.getGstRate(), p.getCessRate());
    }

    private static String str(UUID id) {
        return id == null ? null : id.toString();
    }
}
