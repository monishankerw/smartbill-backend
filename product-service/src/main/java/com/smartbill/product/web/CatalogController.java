package com.smartbill.product.web;

import com.smartbill.common.dto.ApiResponse;
import com.smartbill.product.service.CatalogServices;
import com.smartbill.product.web.dto.ProductDtos;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** {@code /api/v1/categories}, {@code /brands}, {@code /units} (API catalog). DELETE archives. */
@RestController
@RequestMapping("/api/v1")
public class CatalogController {

    private final CatalogServices.CategoryService categories;
    private final CatalogServices.BrandService brands;
    private final CatalogServices.UnitService units;

    public CatalogController(CatalogServices.CategoryService categories, CatalogServices.BrandService brands,
                             CatalogServices.UnitService units) {
        this.categories = categories;
        this.brands = brands;
        this.units = units;
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('product:write')")
    public ApiResponse<ProductDtos.CategoryResponse> createCategory(@Valid @RequestBody ProductDtos.CategoryRequest request) {
        return ApiResponse.success(categories.create(request), "Category created");
    }

    @GetMapping("/categories")
    @PreAuthorize("hasAuthority('product:read')")
    public ApiResponse<List<ProductDtos.CategoryResponse>> categories(@RequestParam(defaultValue = "false") boolean includeArchived) {
        return ApiResponse.success(categories.list(includeArchived));
    }

    @GetMapping("/categories/{id}")
    @PreAuthorize("hasAuthority('product:read')")
    public ApiResponse<ProductDtos.CategoryResponse> category(@PathVariable UUID id) {
        return ApiResponse.success(categories.get(id));
    }

    @PutMapping("/categories/{id}")
    @PreAuthorize("hasAuthority('product:write')")
    public ApiResponse<ProductDtos.CategoryResponse> updateCategory(@PathVariable UUID id,
                                                                    @Valid @RequestBody ProductDtos.CategoryRequest request) {
        return ApiResponse.success(categories.update(id, request), "Category updated");
    }

    @DeleteMapping("/categories/{id}")
    @PreAuthorize("hasAuthority('product:write')")
    public ApiResponse<ProductDtos.CategoryResponse> archiveCategory(@PathVariable UUID id) {
        return ApiResponse.success(categories.archive(id), "Category archived");
    }

    @PostMapping("/brands")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('product:write')")
    public ApiResponse<ProductDtos.BrandResponse> createBrand(@Valid @RequestBody ProductDtos.BrandRequest request) {
        return ApiResponse.success(brands.create(request), "Brand created");
    }

    @GetMapping("/brands")
    @PreAuthorize("hasAuthority('product:read')")
    public ApiResponse<List<ProductDtos.BrandResponse>> brands(@RequestParam(defaultValue = "false") boolean includeArchived) {
        return ApiResponse.success(brands.list(includeArchived));
    }

    @PutMapping("/brands/{id}")
    @PreAuthorize("hasAuthority('product:write')")
    public ApiResponse<ProductDtos.BrandResponse> updateBrand(@PathVariable UUID id,
                                                              @Valid @RequestBody ProductDtos.BrandRequest request) {
        return ApiResponse.success(brands.update(id, request), "Brand updated");
    }

    @DeleteMapping("/brands/{id}")
    @PreAuthorize("hasAuthority('product:write')")
    public ApiResponse<ProductDtos.BrandResponse> archiveBrand(@PathVariable UUID id) {
        return ApiResponse.success(brands.archive(id), "Brand archived");
    }

    @PostMapping("/units")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('product:write')")
    public ApiResponse<ProductDtos.UnitResponse> createUnit(@Valid @RequestBody ProductDtos.UnitRequest request) {
        return ApiResponse.success(units.create(request), "Unit created");
    }

    @GetMapping("/units")
    @PreAuthorize("hasAuthority('product:read')")
    public ApiResponse<List<ProductDtos.UnitResponse>> units(@RequestParam(defaultValue = "false") boolean includeArchived) {
        return ApiResponse.success(units.list(includeArchived));
    }

    @PutMapping("/units/{id}")
    @PreAuthorize("hasAuthority('product:write')")
    public ApiResponse<ProductDtos.UnitResponse> updateUnit(@PathVariable UUID id,
                                                            @Valid @RequestBody ProductDtos.UnitRequest request) {
        return ApiResponse.success(units.update(id, request), "Unit updated");
    }

    @DeleteMapping("/units/{id}")
    @PreAuthorize("hasAuthority('product:write')")
    public ApiResponse<ProductDtos.UnitResponse> archiveUnit(@PathVariable UUID id) {
        return ApiResponse.success(units.archive(id), "Unit archived");
    }
}
