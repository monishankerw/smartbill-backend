package com.smartbill.product.service;

import com.smartbill.common.exception.BusinessException;
import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.exception.ResourceNotFoundException;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.common.util.IdGenerator;
import com.smartbill.product.config.ProductProperties;
import com.smartbill.product.domain.Product;
import com.smartbill.product.domain.ProductImage;
import com.smartbill.product.mapper.ProductMapper;
import com.smartbill.product.repository.ProductImageRepository;
import com.smartbill.product.repository.ProductRepository;
import com.smartbill.product.storage.ImageStorage;
import com.smartbill.product.web.dto.ProductDtos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

/**
 * Product pictures: PNG, JPEG or WebP, recognised by their file signature (the client's declared
 * content type is not trusted), up to 2 MB and 5 per product.
 */
@Service
public class ProductImageService {

    public record ImageContent(String contentType, String fileName, byte[] bytes) {
    }

    private final ProductRepository products;
    private final ProductImageRepository images;
    private final ImageStorage storage;
    private final ProductMapper mapper;
    private final ProductProperties properties;

    public ProductImageService(ProductRepository products, ProductImageRepository images, ImageStorage storage,
                               ProductMapper mapper, ProductProperties properties) {
        this.products = products;
        this.images = images;
        this.storage = storage;
        this.mapper = mapper;
        this.properties = properties;
    }

    @Transactional
    public ProductDtos.ImageResponse upload(UUID productId, MultipartFile file) {
        Product product = products.findById(productId).orElseThrow(() -> new ResourceNotFoundException("Product", productId));
        if (file == null || file.isEmpty()) {
            throw new ValidationException("file", "Choose an image file");
        }
        if (file.getSize() > properties.getMaxImageSize().toBytes()) {
            throw new BusinessException(ErrorCode.PAYLOAD_TOO_LARGE, "Images can be at most "
                    + properties.getMaxImageSize().toMegabytes() + " MB");
        }
        if (images.countByProductId(productId) >= properties.getMaxImagesPerProduct()) {
            throw new BusinessException("A product can have at most " + properties.getMaxImagesPerProduct() + " images");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new ValidationException("file", "The upload could not be read");
        }
        String[] kind = detect(bytes);
        if (kind == null) {
            throw new BusinessException(ErrorCode.UNSUPPORTED_MEDIA_TYPE, "Only PNG, JPEG or WebP images are accepted");
        }
        UUID imageId = IdGenerator.newId();
        String key = product.getTenantId() + "/" + productId + "/" + imageId + "." + kind[1];
        storage.store(key, bytes);
        try {
            ProductImage image = new ProductImage(imageId, productId, safeName(file.getOriginalFilename(), kind[1]),
                    kind[0], bytes.length, key);
            images.saveAndFlush(image);
            return mapper.toImage(productId, image);
        } catch (RuntimeException e) {
            storage.delete(key);
            throw e;
        }
    }

    @Transactional
    public void delete(UUID productId, UUID imageId) {
        ProductImage image = images.findByIdAndProductId(imageId, productId)
                .orElseThrow(() -> new ResourceNotFoundException("Image", imageId));
        images.delete(image);
        String key = image.getStorageKey();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                storage.delete(key);
            }
        });
    }

    @Transactional(readOnly = true)
    public ImageContent load(UUID productId, UUID imageId) {
        ProductImage image = images.findByIdAndProductId(imageId, productId)
                .orElseThrow(() -> new ResourceNotFoundException("Image", imageId));
        return new ImageContent(image.getContentType(), image.getFileName(), storage.load(image.getStorageKey()));
    }

    /** Returns {content type, extension} from magic bytes, or null. */
    static String[] detect(byte[] b) {
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return new String[]{"image/png", "png"};
        }
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return new String[]{"image/jpeg", "jpg"};
        }
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return new String[]{"image/webp", "webp"};
        }
        return null;
    }

    private static String safeName(String original, String extension) {
        String base = original == null ? "" : original.replaceAll("[^A-Za-z0-9._ -]", "_").trim();
        if (base.isEmpty()) {
            base = "image." + extension;
        }
        return base.length() > 200 ? base.substring(0, 200) : base;
    }
}
