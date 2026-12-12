package com.smartbill.product.service;

import com.smartbill.common.exception.BusinessException;
import com.smartbill.common.exception.DuplicateResourceException;
import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.exception.ResourceNotFoundException;
import com.smartbill.product.domain.Brand;
import com.smartbill.product.domain.CatalogStatus;
import com.smartbill.product.domain.ProductStatus;
import com.smartbill.product.mapper.ProductMapper;
import com.smartbill.product.repository.BrandRepository;
import com.smartbill.product.repository.ProductRepository;
import com.smartbill.product.web.dto.ProductDtos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class BrandServiceImpl implements CatalogServices.BrandService {

    private final BrandRepository brands;
    private final ProductRepository products;
    private final ProductMapper mapper;

    public BrandServiceImpl(BrandRepository brands, ProductRepository products, ProductMapper mapper) {
        this.brands = brands;
        this.products = products;
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public ProductDtos.BrandResponse create(ProductDtos.BrandRequest request) {
        String name = request.name().trim();
        if (brands.existsByNameIgnoreCaseAndStatus(name, CatalogStatus.ACTIVE)) {
            throw new DuplicateResourceException("Brand", "name", name);
        }
        Brand brand = new Brand(name, Ids.blankToNull(request.description()));
        brands.save(brand);
        return mapper.toResponse(brand);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductDtos.BrandResponse> list(boolean includeArchived) {
        return (includeArchived ? brands.findAllByOrderByName() : brands.findByStatusOrderByName(CatalogStatus.ACTIVE))
                .stream().map(mapper::toResponse).toList();
    }

    @Override
    @Transactional
    public ProductDtos.BrandResponse update(UUID id, ProductDtos.BrandRequest request) {
        Brand brand = find(id);
        String name = request.name().trim();
        brands.findFirstByNameIgnoreCaseAndStatus(name, CatalogStatus.ACTIVE)
                .filter(other -> !other.getId().equals(id))
                .ifPresent(other -> {
                    throw new DuplicateResourceException("Brand", "name", name);
                });
        brand.update(name, Ids.blankToNull(request.description()));
        return mapper.toResponse(brand);
    }

    @Override
    @Transactional
    public ProductDtos.BrandResponse archive(UUID id) {
        Brand brand = find(id);
        if (products.existsByBrandIdAndStatusNot(id, ProductStatus.ARCHIVED)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Products still use this brand");
        }
        brand.archive();
        return mapper.toResponse(brand);
    }

    Brand find(UUID id) {
        return brands.findById(id).orElseThrow(() -> new ResourceNotFoundException("Brand", id));
    }
}
