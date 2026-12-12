package com.smartbill.product.service;

import com.smartbill.common.dto.PaginatedResponse;
import com.smartbill.common.exception.DuplicateResourceException;
import com.smartbill.common.exception.ResourceNotFoundException;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.common.util.MoneyUtils;
import com.smartbill.common.web.SortParser;
import com.smartbill.product.domain.Brand;
import com.smartbill.product.domain.Category;
import com.smartbill.product.domain.Product;
import com.smartbill.product.domain.ProductImage;
import com.smartbill.product.domain.ProductStatus;
import com.smartbill.product.domain.Unit;
import com.smartbill.product.events.ProductEvents;
import com.smartbill.product.mapper.ProductMapper;
import com.smartbill.product.repository.BrandRepository;
import com.smartbill.product.repository.CategoryRepository;
import com.smartbill.product.repository.ProductImageRepository;
import com.smartbill.product.repository.ProductRepository;
import com.smartbill.product.repository.UnitRepository;
import com.smartbill.product.web.dto.ProductDtos;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ProductServiceImpl implements ProductService {

    static final int MAX_PAGE_SIZE = 100;
    static final Map<String, String> SORTABLE = Map.of("name", "name", "sku", "sku", "sellingPrice", "sellingPrice",
            "mrp", "mrp", "createdAt", "createdAt", "updatedAt", "updatedAt");

    private final ProductRepository products;
    private final CategoryRepository categories;
    private final BrandRepository brands;
    private final UnitRepository units;
    private final ProductImageRepository images;
    private final ProductMapper mapper;
    private final ProductEventPublisher events;

    public ProductServiceImpl(ProductRepository products, CategoryRepository categories, BrandRepository brands,
                              UnitRepository units, ProductImageRepository images, ProductMapper mapper,
                              ProductEventPublisher events) {
        this.products = products;
        this.categories = categories;
        this.brands = brands;
        this.units = units;
        this.images = images;
        this.mapper = mapper;
        this.events = events;
    }

    @Override
    @Transactional
    public ProductDtos.ProductResponse create(ProductDtos.ProductRequest request) {
        if (request.sku() == null || request.sku().isBlank()) {
            throw new ValidationException("sku", "SKU is required");
        }
        String sku = normaliseSku(request.sku());
        if (products.existsBySku(sku)) {
            throw new DuplicateResourceException("Product", "SKU", sku);
        }
        Product product = new Product(sku);
        Unit unit = applyValidated(product, request, null);
        saveChecked(product, sku);
        events.publish(ProductEvents.PRODUCT_CREATED, product, unit);
        return view(product);
    }

    @Override
    @Transactional(readOnly = true)
    public PaginatedResponse<ProductDtos.ProductResponse> list(String q, UUID categoryId, UUID brandId, String status,
                                                              List<String> sort, int page, int size) {
        ProductStatus statusFilter = parseStatus(status);
        Sort order = SortParser.parse(sort, SORTABLE, Sort.by("name"));
        Page<Product> result = products.list(like(q), categoryId, brandId, statusFilter, pageable(page, size, order));
        return page(result);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductDtos.ProductResponse get(UUID id) {
        return view(find(id));
    }

    @Override
    @Transactional
    public ProductDtos.ProductResponse update(UUID id, ProductDtos.ProductRequest request) {
        Product product = find(id);
        if (request.sku() != null && !request.sku().isBlank() && !normaliseSku(request.sku()).equals(product.getSku())) {
            throw new ValidationException("sku", "The SKU of an existing product cannot be changed");
        }
        List<Object> pricesBefore = priceFields(product);
        Unit unit = applyValidated(product, request, id);
        saveChecked(product, product.getSku());
        events.publish(ProductEvents.PRODUCT_UPDATED, product, unit);
        if (!pricesBefore.equals(priceFields(product))) {
            events.publish(ProductEvents.PRICE_CHANGED, product, unit);
        }
        return view(product);
    }

    @Override
    @Transactional
    public ProductDtos.ProductResponse archive(UUID id) {
        return changeStatus(id, ProductStatus.ARCHIVED.name());
    }

    @Override
    @Transactional
    public ProductDtos.ProductResponse changeStatus(UUID id, String status) {
        Product product = find(id);
        ProductStatus target = parseStatus(status);
        if (target == null) {
            throw new ValidationException("status", "Status is required");
        }
        if (product.getStatus() != target) {
            product.setStatus(target);
            events.publish(ProductEvents.STATUS_CHANGED, product, units.findById(product.getUnitId()).orElse(null));
        }
        return view(product);
    }

    @Override
    @Transactional(readOnly = true)
    public PaginatedResponse<ProductDtos.ProductResponse> search(String q, int page, int size) {
        if (q == null || q.trim().length() < 2) {
            throw new ValidationException("q", "Type at least 2 characters");
        }
        String term = q.trim();
        String upper = term.toUpperCase(Locale.ROOT);
        Page<Product> result = products.search("%" + term.toLowerCase(Locale.ROOT) + "%", upper + "%", upper,
                pageable(page, size, Sort.by("name")));
        return page(result);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductDtos.ProductResponse byBarcode(String barcode) {
        return view(products.findByBarcode(barcode.trim())
                .orElseThrow(() -> new ResourceNotFoundException("No product with barcode " + barcode)));
    }

    @Override
    @Transactional(readOnly = true)
    public ProductDtos.ProductResponse bySku(String sku) {
        return view(products.findBySku(normaliseSku(sku))
                .orElseThrow(() -> new ResourceNotFoundException("No product with SKU " + sku)));
    }

    @Override
    @Transactional(readOnly = true)
    public ProductDtos.BatchResponse batch(List<String> ids) {
        Set<UUID> requested = new LinkedHashSet<>();
        List<String> missing = new ArrayList<>();
        for (String id : ids) {
            try {
                requested.add(UUID.fromString(id.trim()));
            } catch (IllegalArgumentException e) {
                missing.add(id);
            }
        }
        Map<UUID, Product> found = products.findByIdIn(requested).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        Map<UUID, Unit> unitsById = units.findAllById(found.values().stream().map(Product::getUnitId)
                .collect(Collectors.toSet())).stream().collect(Collectors.toMap(Unit::getId, Function.identity()));
        List<ProductDtos.ProductSnapshot> snapshots = new ArrayList<>();
        for (UUID id : requested) {
            Product product = found.get(id);
            if (product == null) {
                missing.add(id.toString());
            } else {
                snapshots.add(mapper.toSnapshot(product, unitsById.get(product.getUnitId())));
            }
        }
        return new ProductDtos.BatchResponse(snapshots, missing);
    }

    /**
     * Validates references and business rules, then applies the request.
     * <ul>
     *   <li>category, brand and unit must exist in the tenant and be active;</li>
     *   <li>GST must be a recognised rate; cess 0–400%;</li>
     *   <li>the tax-inclusive selling price may not exceed the MRP (Legal Metrology rule);</li>
     *   <li>barcode unique in the tenant; a fractional reorder level needs a decimal unit.</li>
     * </ul>
     */
    public Unit applyValidated(Product product, ProductDtos.ProductRequest r, UUID selfId) {
        List<com.smartbill.common.dto.FieldErrorDetail> errors = new ArrayList<>();
        UUID categoryId = Ids.optional(r.categoryId(), "categoryId");
        UUID brandId = Ids.optional(r.brandId(), "brandId");
        UUID unitId = Ids.optional(r.unitId(), "unitId");
        if (categoryId != null && categories.findById(categoryId).filter(Category::isActive).isEmpty()) {
            errors.add(new com.smartbill.common.dto.FieldErrorDetail("categoryId", "Unknown or archived category"));
        }
        if (brandId != null && brands.findById(brandId).filter(Brand::isActive).isEmpty()) {
            errors.add(new com.smartbill.common.dto.FieldErrorDetail("brandId", "Unknown or archived brand"));
        }
        Unit unit = unitId == null ? null : units.findById(unitId).filter(Unit::isActive).orElse(null);
        if (unit == null) {
            errors.add(new com.smartbill.common.dto.FieldErrorDetail("unitId", "Unknown or archived unit"));
        }
        if (!ProductPricing.isValidGstRate(r.gstRate())) {
            errors.add(new com.smartbill.common.dto.FieldErrorDetail("gstRate", "Not a valid GST rate; use one of "
                    + ProductPricing.GST_RATES.stream().map(BigDecimal::toPlainString).toList()));
        }
        BigDecimal cess = r.cessRate() == null ? BigDecimal.ZERO : r.cessRate();
        if (cess.compareTo(ProductPricing.MAX_CESS) > 0) {
            errors.add(new com.smartbill.common.dto.FieldErrorDetail("cessRate", "Cess cannot exceed 400%"));
        }
        boolean includesTax = r.priceIncludesTax() == null || r.priceIncludesTax();
        if (r.mrp() != null && r.gstRate() != null && r.sellingPrice() != null && errors.stream()
                .noneMatch(e -> e.field().equals("gstRate"))) {
            BigDecimal inclusive = ProductPricing.taxInclusivePrice(r.sellingPrice(), includesTax, r.gstRate(), cess);
            if (inclusive.compareTo(r.mrp()) > 0) {
                errors.add(new com.smartbill.common.dto.FieldErrorDetail("sellingPrice",
                        "Selling price including tax (" + inclusive.toPlainString() + ") cannot exceed the MRP"));
            }
        }
        String barcode = Ids.blankToNull(r.barcode());
        if (barcode != null && (selfId == null ? products.existsByBarcode(barcode)
                : products.existsByBarcodeAndIdNot(barcode, selfId))) {
            errors.add(new com.smartbill.common.dto.FieldErrorDetail("barcode", "Another product already uses this barcode"));
        }
        if (r.reorderLevel() != null && unit != null && !unit.isAllowDecimal()
                && r.reorderLevel().stripTrailingZeros().scale() > 0) {
            errors.add(new com.smartbill.common.dto.FieldErrorDetail("reorderLevel", "Unit " + unit.getCode()
                    + " does not allow fractional quantities"));
        }
        if (!errors.isEmpty()) {
            if (errors.size() == 1 && errors.getFirst().field().equals("barcode")) {
                throw new DuplicateResourceException("Product", "barcode", barcode);
            }
            throw new ValidationException("Product validation failed", errors);
        }
        product.apply(r.name().trim(), barcode, Ids.blankToNull(r.description()), categoryId, brandId, unitId,
                Ids.blankToNull(r.hsnCode()), r.gstRate().setScale(2, java.math.RoundingMode.UNNECESSARY), cess.setScale(2, java.math.RoundingMode.HALF_UP),
                r.mrp() == null ? null : MoneyUtils.normalize(r.mrp()),
                r.purchasePrice() == null ? MoneyUtils.ZERO : MoneyUtils.normalize(r.purchasePrice()),
                MoneyUtils.normalize(r.sellingPrice()), includesTax,
                r.trackInventory() == null || r.trackInventory(),
                r.reorderLevel() == null ? null : r.reorderLevel().setScale(3, java.math.RoundingMode.HALF_UP));
        return unit;
    }

    private void saveChecked(Product product, String sku) {
        try {
            products.saveAndFlush(product);
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateResourceException("A product with this SKU or barcode already exists (" + sku + ")");
        }
    }

    ProductDtos.ProductResponse view(Product product) {
        Category category = product.getCategoryId() == null ? null : categories.findById(product.getCategoryId()).orElse(null);
        Brand brand = product.getBrandId() == null ? null : brands.findById(product.getBrandId()).orElse(null);
        Unit unit = units.findById(product.getUnitId()).orElse(null);
        List<ProductImage> productImages = images.findByProductIdOrderByCreatedAt(product.getId());
        return mapper.toResponse(product, category, brand, unit, productImages);
    }

    private PaginatedResponse<ProductDtos.ProductResponse> page(Page<Product> result) {
        List<Product> content = result.getContent();
        Map<UUID, Category> categoryMap = byId(categories.findAllById(ids(content, Product::getCategoryId)), Category::getId);
        Map<UUID, Brand> brandMap = byId(brands.findAllById(ids(content, Product::getBrandId)), Brand::getId);
        Map<UUID, Unit> unitMap = byId(units.findAllById(ids(content, Product::getUnitId)), Unit::getId);
        List<ProductDtos.ProductResponse> items = content.stream().map(p -> mapper.toResponse(p,
                p.getCategoryId() == null ? null : categoryMap.get(p.getCategoryId()),
                p.getBrandId() == null ? null : brandMap.get(p.getBrandId()), unitMap.get(p.getUnitId()),
                List.of())).toList();
        return PaginatedResponse.of(items, result.getTotalElements(), result.getNumber(), result.getSize());
    }

    private static <T> Set<UUID> ids(List<Product> content, Function<Product, UUID> getter) {
        return content.stream().map(getter).filter(Objects::nonNull).collect(Collectors.toSet());
    }

    private static <T> Map<UUID, T> byId(List<T> entities, Function<T, UUID> id) {
        Map<UUID, T> map = new HashMap<>();
        entities.forEach(e -> map.put(id.apply(e), e));
        return map;
    }

    Product find(UUID id) {
        return products.findById(id).orElseThrow(() -> new ResourceNotFoundException("Product", id));
    }

    public static String normaliseSku(String sku) {
        return sku.trim().toUpperCase(Locale.ROOT);
    }

    private static List<Object> priceFields(Product p) {
        return java.util.Arrays.asList(p.getSellingPrice(), p.getMrp(), p.getPurchasePrice(), p.getGstRate(),
                p.getCessRate(), p.isPriceIncludesTax());
    }

    private static ProductStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return ProductStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ValidationException("status", "Use ACTIVE, INACTIVE or ARCHIVED");
        }
    }

    private static String like(String q) {
        return q == null || q.isBlank() ? null : "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
    }

    private static PageRequest pageable(int page, int size, Sort sort) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE), sort);
    }
}
