package com.smartbill.product.service;

import com.smartbill.common.exception.BusinessException;
import com.smartbill.common.exception.DuplicateResourceException;
import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.exception.ResourceNotFoundException;
import com.smartbill.product.domain.CatalogStatus;
import com.smartbill.product.domain.ProductStatus;
import com.smartbill.product.domain.Unit;
import com.smartbill.product.mapper.ProductMapper;
import com.smartbill.product.repository.ProductRepository;
import com.smartbill.product.repository.UnitRepository;
import com.smartbill.product.web.dto.ProductDtos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class UnitServiceImpl implements CatalogServices.UnitService {

    /** Units every new shop starts with: code, name, whether fractional quantities are allowed. */
    static final List<Object[]> DEFAULT_UNITS = List.of(
            new Object[]{"PCS", "Pieces", false}, new Object[]{"KG", "Kilogram", true},
            new Object[]{"G", "Gram", true}, new Object[]{"L", "Litre", true}, new Object[]{"ML", "Millilitre", true},
            new Object[]{"M", "Metre", true}, new Object[]{"BOX", "Box", false}, new Object[]{"PACK", "Pack", false},
            new Object[]{"DOZ", "Dozen", false}, new Object[]{"BAG", "Bag", false});

    private final UnitRepository units;
    private final ProductRepository products;
    private final ProductMapper mapper;

    public UnitServiceImpl(UnitRepository units, ProductRepository products, ProductMapper mapper) {
        this.units = units;
        this.products = products;
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public ProductDtos.UnitResponse create(ProductDtos.UnitRequest request) {
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (units.existsByCode(code)) {
            throw new DuplicateResourceException("Unit", "code", code);
        }
        Unit unit = new Unit(code, request.name().trim(), Boolean.TRUE.equals(request.allowDecimal()));
        units.save(unit);
        return mapper.toResponse(unit);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductDtos.UnitResponse> list(boolean includeArchived) {
        return (includeArchived ? units.findAllByOrderByCode() : units.findByStatusOrderByCode(CatalogStatus.ACTIVE))
                .stream().map(mapper::toResponse).toList();
    }

    @Override
    @Transactional
    public ProductDtos.UnitResponse update(UUID id, ProductDtos.UnitRequest request) {
        Unit unit = find(id);
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        units.findByCode(code).filter(other -> !other.getId().equals(id)).ifPresent(other -> {
            throw new DuplicateResourceException("Unit", "code", code);
        });
        boolean allowDecimal = Boolean.TRUE.equals(request.allowDecimal());
        if (unit.isAllowDecimal() && !allowDecimal && products.existsByUnitIdAndStatusNot(id, ProductStatus.ARCHIVED)) {
            throw new BusinessException(ErrorCode.CONFLICT,
                    "Products using this unit may have fractional stock; create a new unit instead");
        }
        unit.update(code, request.name().trim(), allowDecimal);
        return mapper.toResponse(unit);
    }

    @Override
    @Transactional
    public ProductDtos.UnitResponse archive(UUID id) {
        Unit unit = find(id);
        if (products.existsByUnitIdAndStatusNot(id, ProductStatus.ARCHIVED)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Products still use this unit");
        }
        unit.archive();
        return mapper.toResponse(unit);
    }

    @Override
    @Transactional
    public int seedDefaults() {
        if (units.count() > 0) {
            return 0;
        }
        for (Object[] row : DEFAULT_UNITS) {
            units.save(new Unit((String) row[0], (String) row[1], (Boolean) row[2]));
        }
        return DEFAULT_UNITS.size();
    }

    Unit find(UUID id) {
        return units.findById(id).orElseThrow(() -> new ResourceNotFoundException("Unit", id));
    }
}
