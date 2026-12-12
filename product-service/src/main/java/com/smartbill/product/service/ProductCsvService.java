package com.smartbill.product.service;

import com.smartbill.common.exception.DuplicateResourceException;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.product.config.ProductProperties;
import com.smartbill.product.domain.Brand;
import com.smartbill.product.domain.CatalogStatus;
import com.smartbill.product.domain.Category;
import com.smartbill.product.domain.Product;
import com.smartbill.product.domain.ProductStatus;
import com.smartbill.product.domain.Unit;
import com.smartbill.product.events.ProductEvents;
import com.smartbill.product.repository.BrandRepository;
import com.smartbill.product.repository.CategoryRepository;
import com.smartbill.product.repository.ProductRepository;
import com.smartbill.product.repository.UnitRepository;
import com.smartbill.product.web.dto.ProductDtos;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * CSV import and export with one column layout, so an exported file can be edited and imported
 * back. Import upserts by SKU: rows with errors are reported and skipped, valid rows are applied in
 * one transaction ({@code dryRun=true} validates and rolls back).
 */
@Service
public class ProductCsvService {

    public static final List<String> COLUMNS = List.of("name", "sku", "barcode", "category", "brand", "unit", "hsnCode",
            "gstRate", "cessRate", "mrp", "purchasePrice", "sellingPrice", "priceIncludesTax", "trackInventory",
            "reorderLevel", "description", "status");
    private static final List<String> REQUIRED = List.of("name", "sku", "unit", "gstRate", "sellingPrice");
    private static final int MAX_REPORTED_ERRORS = 500;

    private final ProductRepository products;
    private final CategoryRepository categories;
    private final BrandRepository brands;
    private final UnitRepository units;
    private final ProductServiceImpl productService;
    private final ProductEventPublisher events;
    private final ProductProperties properties;

    public ProductCsvService(ProductRepository products, CategoryRepository categories, BrandRepository brands,
                             UnitRepository units, ProductServiceImpl productService, ProductEventPublisher events,
                             ProductProperties properties) {
        this.products = products;
        this.categories = categories;
        this.brands = brands;
        this.units = units;
        this.productService = productService;
        this.events = events;
        this.properties = properties;
    }

    @Transactional
    public ProductDtos.ImportReport importCsv(InputStream input, boolean dryRun) {
        List<ProductDtos.ImportError> errors = new ArrayList<>();
        int rows = 0;
        int created = 0;
        int updated = 0;
        Set<Integer> failedRows = new HashSet<>();
        Map<String, Category> categoryByName = new HashMap<>();
        categories.findByStatusOrderByName(CatalogStatus.ACTIVE)
                .forEach(c -> categoryByName.putIfAbsent(c.getName().toLowerCase(Locale.ROOT), c));
        Map<String, Brand> brandByName = new HashMap<>();
        brands.findByStatusOrderByName(CatalogStatus.ACTIVE).forEach(b -> brandByName.put(b.getName().toLowerCase(Locale.ROOT), b));
        Map<String, Unit> unitByCode = new HashMap<>();
        units.findByStatusOrderByCode(CatalogStatus.ACTIVE).forEach(u -> unitByCode.put(u.getCode(), u));
        Set<String> seenSkus = new HashSet<>();
        Set<String> seenBarcodes = new HashSet<>();

        try (Reader reader = new InputStreamReader(input, StandardCharsets.UTF_8);
             CSVParser parser = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true)
                     .setIgnoreHeaderCase(true).setTrim(true).setIgnoreEmptyLines(true).get().parse(skipBom(reader))) {
            Map<String, Integer> header = new HashMap<>();
            parser.getHeaderMap().forEach((name, index) -> header.put(name.replace("﻿", "").trim().toLowerCase(Locale.ROOT), index));
            List<String> missing = REQUIRED.stream().filter(c -> !header.containsKey(c.toLowerCase(Locale.ROOT))).toList();
            if (!missing.isEmpty()) {
                throw new ValidationException("file", "Missing required columns: " + missing + "; expected " + COLUMNS);
            }
            for (CSVRecord record : parser) {
                rows++;
                int line = (int) record.getRecordNumber() + 1;
                if (rows > properties.getImportMaxRows()) {
                    throw new ValidationException("file", "At most " + properties.getImportMaxRows() + " rows per import");
                }
                List<ProductDtos.ImportError> rowErrors = new ArrayList<>();
                ProductDtos.ProductRequest request = toRequest(record, header, line, categoryByName, brandByName,
                        unitByCode, rowErrors);
                String sku = request.sku() == null ? "" : ProductServiceImpl.normaliseSku(request.sku());
                if (!sku.isEmpty() && !seenSkus.add(sku)) {
                    rowErrors.add(new ProductDtos.ImportError(line, "sku", "Duplicate SKU in this file"));
                }
                if (request.barcode() != null && !request.barcode().isBlank() && !seenBarcodes.add(request.barcode().trim())) {
                    rowErrors.add(new ProductDtos.ImportError(line, "barcode", "Duplicate barcode in this file"));
                }
                if (rowErrors.isEmpty()) {
                    try {
                        if (apply(request, sku)) {
                            created++;
                        } else {
                            updated++;
                        }
                    } catch (ValidationException e) {
                        e.getFieldErrors().forEach(fe -> rowErrors.add(new ProductDtos.ImportError(line, fe.field(), fe.message())));
                        if (e.getFieldErrors().isEmpty()) {
                            rowErrors.add(new ProductDtos.ImportError(line, null, e.getMessage()));
                        }
                    } catch (DuplicateResourceException e) {
                        rowErrors.add(new ProductDtos.ImportError(line, "barcode", e.getMessage()));
                    }
                }
                if (!rowErrors.isEmpty()) {
                    failedRows.add(line);
                    rowErrors.stream().limit(Math.max(0, MAX_REPORTED_ERRORS - errors.size())).forEach(errors::add);
                }
            }
        } catch (IOException | IllegalStateException | IllegalArgumentException e) {
            throw new ValidationException("file", "The file is not valid CSV: " + e.getMessage());
        }
        if (dryRun) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
        }
        return new ProductDtos.ImportReport(dryRun, rows, created, updated, failedRows.size(), errors);
    }

    /** @return true if created, false if an existing SKU was updated */
    private boolean apply(ProductDtos.ProductRequest request, String sku) {
        Product existing = products.findBySku(sku).orElse(null);
        if (existing == null) {
            Product product = new Product(sku);
            Unit unit = productService.applyValidated(product, request, null);
            products.saveAndFlush(product);
            events.publish(ProductEvents.PRODUCT_CREATED, product, unit);
            return true;
        }
        Unit unit = productService.applyValidated(existing, request, existing.getId());
        products.saveAndFlush(existing);
        events.publish(ProductEvents.PRODUCT_UPDATED, existing, unit);
        return false;
    }

    private static ProductDtos.ProductRequest toRequest(CSVRecord record, Map<String, Integer> header, int line,
                                                        Map<String, Category> categoryByName, Map<String, Brand> brandByName,
                                                        Map<String, Unit> unitByCode, List<ProductDtos.ImportError> errors) {
        String name = cell(record, header, "name");
        if (name == null) {
            errors.add(new ProductDtos.ImportError(line, "name", "Name is required"));
        } else if (name.length() > 200) {
            errors.add(new ProductDtos.ImportError(line, "name", "At most 200 characters"));
        }
        String sku = cell(record, header, "sku");
        if (sku == null || !sku.matches("^[A-Za-z0-9._/-]{1,64}$")) {
            errors.add(new ProductDtos.ImportError(line, "sku", "SKU is required: up to 64 of A-Z, 0-9, . _ / -"));
        }
        String barcode = cell(record, header, "barcode");
        if (barcode != null && !barcode.matches("^[0-9A-Za-z-]{4,64}$")) {
            errors.add(new ProductDtos.ImportError(line, "barcode", "Must be 4-64 letters, digits or -"));
        }
        String hsn = cell(record, header, "hsncode");
        if (hsn != null && !hsn.matches("^(\\d{4}|\\d{6}|\\d{8})$")) {
            errors.add(new ProductDtos.ImportError(line, "hsnCode", "Must be a 4, 6 or 8 digit HSN/SAC code"));
        }
        String category = cell(record, header, "category");
        String categoryId = null;
        if (category != null) {
            Category found = categoryByName.get(category.toLowerCase(Locale.ROOT));
            if (found == null) {
                errors.add(new ProductDtos.ImportError(line, "category", "Unknown category '" + category + "'"));
            } else {
                categoryId = found.getId().toString();
            }
        }
        String brand = cell(record, header, "brand");
        String brandId = null;
        if (brand != null) {
            Brand found = brandByName.get(brand.toLowerCase(Locale.ROOT));
            if (found == null) {
                errors.add(new ProductDtos.ImportError(line, "brand", "Unknown brand '" + brand + "'"));
            } else {
                brandId = found.getId().toString();
            }
        }
        String unitCode = cell(record, header, "unit");
        String unitId = null;
        Unit unit = unitCode == null ? null : unitByCode.get(unitCode.toUpperCase(Locale.ROOT));
        if (unit == null) {
            errors.add(new ProductDtos.ImportError(line, "unit", "Unknown unit code '" + (unitCode == null ? "" : unitCode) + "'"));
        } else {
            unitId = unit.getId().toString();
        }
        BigDecimal gst = number(record, header, "gstrate", "gstRate", line, errors, true);
        BigDecimal cess = number(record, header, "cessrate", "cessRate", line, errors, false);
        BigDecimal mrp = number(record, header, "mrp", "mrp", line, errors, false);
        BigDecimal purchase = number(record, header, "purchaseprice", "purchasePrice", line, errors, false);
        BigDecimal selling = number(record, header, "sellingprice", "sellingPrice", line, errors, true);
        BigDecimal reorder = number(record, header, "reorderlevel", "reorderLevel", line, errors, false);
        Boolean includesTax = bool(record, header, "priceincludestax", "priceIncludesTax", line, errors);
        Boolean track = bool(record, header, "trackinventory", "trackInventory", line, errors);
        String description = cell(record, header, "description");
        return new ProductDtos.ProductRequest(name, sku, barcode, description, categoryId, brandId, unitId, hsn, gst,
                cess, mrp, purchase, selling, includesTax, track, reorder);
    }

    /** Writes every non-archived product (or all, with {@code includeArchived}) as CSV, UTF-8 with BOM. */
    @Transactional(readOnly = true)
    public void exportCsv(OutputStream output, boolean includeArchived) throws IOException {
        Map<UUID, String> categoryNames = new HashMap<>();
        categories.findAllByOrderByName().forEach(c -> categoryNames.put(c.getId(), c.getName()));
        Map<UUID, String> brandNames = new HashMap<>();
        brands.findAllByOrderByName().forEach(b -> brandNames.put(b.getId(), b.getName()));
        Map<UUID, String> unitCodes = new HashMap<>();
        units.findAllByOrderByCode().forEach(u -> unitCodes.put(u.getId(), u.getCode()));
        Writer writer = new OutputStreamWriter(output, StandardCharsets.UTF_8);
        writer.write('﻿');
        CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder().setHeader(COLUMNS.toArray(String[]::new)).get());
        int page = 0;
        Page<Product> batch;
        do {
            batch = products.findAll(PageRequest.of(page++, 500, Sort.by("name").and(Sort.by("id"))));
            for (Product p : batch.getContent()) {
                if (!includeArchived && p.getStatus() == ProductStatus.ARCHIVED) {
                    continue;
                }
                printer.printRecord(safe(p.getName()), safe(p.getSku()), safe(p.getBarcode()),
                        safe(categoryNames.get(p.getCategoryId())), safe(brandNames.get(p.getBrandId())),
                        unitCodes.get(p.getUnitId()), p.getHsnCode(), plain(p.getGstRate()), plain(p.getCessRate()),
                        plain(p.getMrp()), plain(p.getPurchasePrice()), plain(p.getSellingPrice()),
                        p.isPriceIncludesTax(), p.isTrackInventory(), plain(p.getReorderLevel()),
                        safe(p.getDescription()), p.getStatus().name());
            }
        } while (batch.hasNext());
        printer.flush();
    }

    /** Neutralises spreadsheet formula injection: text starting with = + - @ tab or CR is prefixed with '. */
    public static String safeForTest(String value) {
        return safe(value);
    }

    static String safe(String value) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        char first = value.charAt(0);
        return first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r'
                ? "'" + value : value;
    }

    private static String plain(BigDecimal value) {
        return value == null ? null : value.stripTrailingZeros().toPlainString();
    }

    private static Reader skipBom(Reader reader) throws IOException {
        java.io.PushbackReader pushback = new java.io.PushbackReader(reader, 1);
        int first = pushback.read();
        if (first != -1 && first != '﻿') {
            pushback.unread(first);
        }
        return pushback;
    }

    private static String cell(CSVRecord record, Map<String, Integer> header, String column) {
        Integer index = header.get(column.toLowerCase(Locale.ROOT));
        if (index == null || index >= record.size()) {
            return null;
        }
        String value = record.get(index);
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static BigDecimal number(CSVRecord record, Map<String, Integer> header, String column, String field, int line,
                                     List<ProductDtos.ImportError> errors, boolean required) {
        String value = cell(record, header, column);
        if (value == null) {
            if (required) {
                errors.add(new ProductDtos.ImportError(line, field, field + " is required"));
            }
            return null;
        }
        try {
            BigDecimal number = new BigDecimal(value.replace(",", "").replace("₹", "").trim());
            if (number.signum() < 0) {
                errors.add(new ProductDtos.ImportError(line, field, "Must not be negative"));
            }
            return number;
        } catch (NumberFormatException e) {
            errors.add(new ProductDtos.ImportError(line, field, "Not a number: " + value));
            return null;
        }
    }

    private static Boolean bool(CSVRecord record, Map<String, Integer> header, String column, String field, int line,
                                List<ProductDtos.ImportError> errors) {
        String value = cell(record, header, column);
        if (value == null) {
            return null;
        }
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "true", "yes", "y", "1" -> true;
            case "false", "no", "n", "0" -> false;
            default -> {
                errors.add(new ProductDtos.ImportError(line, field, "Use true or false"));
                yield null;
            }
        };
    }
}
