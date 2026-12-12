package com.smartbill.product.service;

import com.smartbill.product.web.dto.ProductDtos;

import java.util.List;
import java.util.UUID;

/** Service interfaces of the catalogue reference data. */
public final class CatalogServices {

    private CatalogServices() {
    }

    public interface CategoryService {
        ProductDtos.CategoryResponse create(ProductDtos.CategoryRequest request);

        List<ProductDtos.CategoryResponse> list(boolean includeArchived);

        ProductDtos.CategoryResponse get(UUID id);

        ProductDtos.CategoryResponse update(UUID id, ProductDtos.CategoryRequest request);

        /** Archives; refused (409) while active sub-categories or non-archived products use it. */
        ProductDtos.CategoryResponse archive(UUID id);
    }

    public interface BrandService {
        ProductDtos.BrandResponse create(ProductDtos.BrandRequest request);

        List<ProductDtos.BrandResponse> list(boolean includeArchived);

        ProductDtos.BrandResponse update(UUID id, ProductDtos.BrandRequest request);

        ProductDtos.BrandResponse archive(UUID id);
    }

    public interface UnitService {
        ProductDtos.UnitResponse create(ProductDtos.UnitRequest request);

        List<ProductDtos.UnitResponse> list(boolean includeArchived);

        ProductDtos.UnitResponse update(UUID id, ProductDtos.UnitRequest request);

        ProductDtos.UnitResponse archive(UUID id);

        /** Creates the standard units for a new tenant; does nothing if the tenant already has units. */
        int seedDefaults();
    }
}
