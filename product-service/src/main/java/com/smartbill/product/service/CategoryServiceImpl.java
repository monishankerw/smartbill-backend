package com.smartbill.product.service;

import com.smartbill.common.exception.BusinessException;
import com.smartbill.common.exception.DuplicateResourceException;
import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.exception.ResourceNotFoundException;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.product.domain.CatalogStatus;
import com.smartbill.product.domain.Category;
import com.smartbill.product.domain.ProductStatus;
import com.smartbill.product.mapper.ProductMapper;
import com.smartbill.product.repository.CategoryRepository;
import com.smartbill.product.repository.ProductRepository;
import com.smartbill.product.web.dto.ProductDtos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class CategoryServiceImpl implements CatalogServices.CategoryService {

    private final CategoryRepository categories;
    private final ProductRepository products;
    private final ProductMapper mapper;

    public CategoryServiceImpl(CategoryRepository categories, ProductRepository products, ProductMapper mapper) {
        this.categories = categories;
        this.products = products;
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public ProductDtos.CategoryResponse create(ProductDtos.CategoryRequest request) {
        UUID parentId = Ids.optional(request.parentId(), "parentId");
        String name = request.name().trim();
        int depth = depthUnder(parentId, null);
        requireUniqueName(name, parentId, null);
        Category category = new Category(name, parentId, Ids.blankToNull(request.description()));
        categories.save(category);
        return mapper.toResponse(category, depth);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductDtos.CategoryResponse> list(boolean includeArchived) {
        List<Category> all = categories.findAllByOrderByName();
        Map<UUID, Category> byId = all.stream().collect(Collectors.toMap(Category::getId, Function.identity()));
        return all.stream().filter(c -> includeArchived || c.isActive())
                .map(c -> mapper.toResponse(c, depth(c, byId))).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ProductDtos.CategoryResponse get(UUID id) {
        Category category = find(id);
        return mapper.toResponse(category, depthUnder(category.getParentId(), null));
    }

    @Override
    @Transactional
    public ProductDtos.CategoryResponse update(UUID id, ProductDtos.CategoryRequest request) {
        Category category = find(id);
        UUID parentId = Ids.optional(request.parentId(), "parentId");
        String name = request.name().trim();
        int depth = depthUnder(parentId, id);
        requireUniqueName(name, parentId, id);
        category.update(name, parentId, Ids.blankToNull(request.description()));
        return mapper.toResponse(category, depth);
    }

    @Override
    @Transactional
    public ProductDtos.CategoryResponse archive(UUID id) {
        Category category = find(id);
        if (categories.existsByParentIdAndStatus(id, CatalogStatus.ACTIVE)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Archive or move the sub-categories first");
        }
        if (products.existsByCategoryIdAndStatusNot(id, ProductStatus.ARCHIVED)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Products still use this category");
        }
        category.archive();
        return mapper.toResponse(category, depthUnder(category.getParentId(), null));
    }

    Category find(UUID id) {
        return categories.findById(id).orElseThrow(() -> new ResourceNotFoundException("Category", id));
    }

    /**
     * Depth the category would have under {@code parentId} (1 = top level). Rejects archived or
     * unknown parents, cycles (moving a category below itself) and trees deeper than allowed.
     */
    private int depthUnder(UUID parentId, UUID self) {
        int depth = 1;
        UUID current = parentId;
        while (current != null) {
            if (current.equals(self)) {
                throw new ValidationException("parentId", "A category cannot be placed under itself");
            }
            Category parent = categories.findById(current)
                    .orElseThrow(() -> new ValidationException("parentId", "Unknown parent category"));
            if (depth == 1 && !parent.isActive()) {
                throw new ValidationException("parentId", "The parent category is archived");
            }
            depth++;
            current = parent.getParentId();
        }
        if (depth > Category.MAX_DEPTH) {
            throw new ValidationException("parentId", "Categories can be nested at most " + Category.MAX_DEPTH + " levels");
        }
        return depth;
    }

    private static int depth(Category category, Map<UUID, Category> byId) {
        int depth = 1;
        UUID parent = category.getParentId();
        while (parent != null && byId.containsKey(parent) && depth < 10) {
            depth++;
            parent = byId.get(parent).getParentId();
        }
        return depth;
    }

    private void requireUniqueName(String name, UUID parentId, UUID self) {
        boolean clash = categories.findActiveByNameAndParent(name, parentId).stream()
                .anyMatch(existing -> !existing.getId().equals(self));
        if (clash) {
            throw new DuplicateResourceException("Category", "name", name);
        }
    }
}
