package com.smartbill.product.web;

import com.smartbill.common.dto.ApiResponse;
import com.smartbill.common.dto.PaginatedResponse;
import com.smartbill.product.service.ProductCsvService;
import com.smartbill.product.service.ProductImageService;
import com.smartbill.product.service.ProductService;
import com.smartbill.product.web.dto.ProductDtos;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/** {@code /api/v1/products}: the 13 product endpoints of the API catalog (+ image download). */
@RestController
@RequestMapping("/api/v1/products")
public class ProductController {

    private final ProductService products;
    private final ProductCsvService csv;
    private final ProductImageService images;

    public ProductController(ProductService products, ProductCsvService csv, ProductImageService images) {
        this.products = products;
        this.csv = csv;
        this.images = images;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('product:write')")
    public ApiResponse<ProductDtos.ProductResponse> create(@Valid @RequestBody ProductDtos.ProductRequest request) {
        return ApiResponse.success(products.create(request), "Product added");
    }

    /** {@code ?q&categoryId&brandId&status&page&size&sort=createdAt,desc}; archived hidden unless asked for. */
    @GetMapping
    @PreAuthorize("hasAuthority('product:read')")
    public ApiResponse<PaginatedResponse<ProductDtos.ProductResponse>> list(
            @RequestParam(required = false) String q, @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID brandId, @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            jakarta.servlet.http.HttpServletRequest http) {
        // Raw values: Spring would split "createdAt,desc" into two list elements.
        String[] sort = http.getParameterValues("sort");
        return ApiResponse.success(products.list(q, categoryId, brandId, status,
                sort == null ? List.of() : List.of(sort), page, size));
    }

    @GetMapping("/search")
    @PreAuthorize("hasAuthority('product:read')")
    public ApiResponse<PaginatedResponse<ProductDtos.ProductResponse>> search(@RequestParam String q,
                                                                             @RequestParam(defaultValue = "0") int page,
                                                                             @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(products.search(q, page, size));
    }

    @GetMapping("/barcode/{barcode}")
    @PreAuthorize("hasAuthority('product:read')")
    public ApiResponse<ProductDtos.ProductResponse> byBarcode(@PathVariable String barcode) {
        return ApiResponse.success(products.byBarcode(barcode));
    }

    @GetMapping("/sku/{sku}")
    @PreAuthorize("hasAuthority('product:read')")
    public ApiResponse<ProductDtos.ProductResponse> bySku(@PathVariable String sku) {
        return ApiResponse.success(products.bySku(sku));
    }

    /** CSV upload (multipart field {@code file}); {@code dryRun=true} only validates. */
    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('product:write')")
    public ApiResponse<ProductDtos.ImportReport> importCsv(@RequestPart("file") MultipartFile file,
                                                          @RequestParam(defaultValue = "false") boolean dryRun)
            throws IOException {
        if (file.isEmpty()) {
            throw new com.smartbill.common.exception.ValidationException("file", "Choose a CSV file");
        }
        ProductDtos.ImportReport report = csv.importCsv(file.getInputStream(), dryRun);
        return ApiResponse.success(report, dryRun ? "Validated (nothing saved)" : "Import finished");
    }

    /** CSV download in the import layout ({@code format=csv}, the only format for now). */
    @GetMapping("/export")
    @PreAuthorize("hasAuthority('product:read')")
    public void export(@RequestParam(defaultValue = "csv") String format,
                       @RequestParam(defaultValue = "false") boolean includeArchived,
                       HttpServletResponse response) throws IOException {
        if (!"csv".equalsIgnoreCase(format)) {
            throw new com.smartbill.common.exception.ValidationException("format", "Only csv is supported");
        }
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                .filename("products.csv", StandardCharsets.UTF_8).build().toString());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        csv.exportCsv(response.getOutputStream(), includeArchived);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('product:read')")
    public ApiResponse<ProductDtos.ProductResponse> get(@PathVariable UUID id) {
        return ApiResponse.success(products.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('product:write')")
    public ApiResponse<ProductDtos.ProductResponse> update(@PathVariable UUID id,
                                                           @Valid @RequestBody ProductDtos.ProductRequest request) {
        return ApiResponse.success(products.update(id, request), "Product updated");
    }

    /** Archives the product (soft delete; it stays on past invoices). */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('product:write')")
    public ApiResponse<ProductDtos.ProductResponse> archive(@PathVariable UUID id) {
        return ApiResponse.success(products.archive(id), "Product archived");
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('product:write')")
    public ApiResponse<ProductDtos.ProductResponse> changeStatus(@PathVariable UUID id,
                                                                 @Valid @RequestBody ProductDtos.StatusRequest request) {
        return ApiResponse.success(products.changeStatus(id, request.status()), "Status changed");
    }

    @PostMapping(path = "/{id}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('product:write')")
    public ApiResponse<ProductDtos.ImageResponse> uploadImage(@PathVariable UUID id,
                                                             @RequestPart("file") MultipartFile file) {
        return ApiResponse.success(images.upload(id, file), "Image uploaded");
    }

    @DeleteMapping("/{id}/images/{imageId}")
    @PreAuthorize("hasAuthority('product:write')")
    public ApiResponse<Void> deleteImage(@PathVariable UUID id, @PathVariable UUID imageId) {
        images.delete(id, imageId);
        return ApiResponse.success(null, "Image removed");
    }

    /** Extension: image bytes (the {@code url} in product responses). */
    @GetMapping("/{id}/images/{imageId}")
    @PreAuthorize("hasAuthority('product:read')")
    public ResponseEntity<byte[]> image(@PathVariable UUID id, @PathVariable UUID imageId) {
        ProductImageService.ImageContent content = images.load(id, imageId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.contentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(content.bytes());
    }
}
