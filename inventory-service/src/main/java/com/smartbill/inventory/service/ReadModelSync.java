package com.smartbill.inventory.service;

import com.smartbill.common.messaging.MalformedEventException;
import com.smartbill.common.tenant.TenantContext;
import com.smartbill.inventory.domain.ProductInfo;
import com.smartbill.inventory.domain.ShopInfo;
import com.smartbill.inventory.events.InventoryEvents;
import com.smartbill.inventory.repository.ProductInfoRepository;
import com.smartbill.inventory.repository.ShopInfoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Keeps the product and shop read models current from their services' events (upserts, any order). */
@Service
public class ReadModelSync {

    private final ProductInfoRepository products;
    private final ShopInfoRepository shops;

    public ReadModelSync(ProductInfoRepository products, ShopInfoRepository shops) {
        this.products = products;
        this.shops = shops;
    }

    @Transactional
    public void onProduct(InventoryEvents.ProductSnapshot snapshot) {
        requireTenant(snapshot.tenantId());
        UUID id = uuid(snapshot.productId());
        ProductInfo product = products.findById(id).orElseGet(() -> new ProductInfo(id));
        product.apply(snapshot.sku(), snapshot.name(), snapshot.unitCode(), snapshot.allowDecimalQuantity(),
                snapshot.trackInventory(), snapshot.reorderLevel(), snapshot.status());
        products.save(product);
    }

    @Transactional
    public void onShop(InventoryEvents.ShopChanged shop) {
        requireTenant(shop.tenantId());
        UUID id = uuid(shop.shopId());
        ShopInfo info = shops.findById(id).orElseGet(() -> new ShopInfo(id));
        info.apply(shop.name(), shop.code(), shop.active());
        shops.save(info);
    }

    private static void requireTenant(String tenantId) {
        if (tenantId == null || !tenantId.equals(TenantContext.requireTenantId())) {
            throw new MalformedEventException("Payload tenant does not match the envelope tenant");
        }
    }

    private static UUID uuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (RuntimeException e) {
            throw new MalformedEventException("Invalid ID " + value);
        }
    }
}
