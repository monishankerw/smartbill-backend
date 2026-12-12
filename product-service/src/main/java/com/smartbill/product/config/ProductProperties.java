package com.smartbill.product.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

/** {@code smartbill.product.*}. */
@ConfigurationProperties(prefix = "smartbill.product")
public class ProductProperties {

    /** Root directory of the local image store (an S3 adapter replaces it in Phase 16). */
    private String imageDir = "./data/product-images";
    private DataSize maxImageSize = DataSize.ofMegabytes(2);
    private int maxImagesPerProduct = 5;
    private int importMaxRows = 5000;
    private final Topics topics = new Topics();

    public String getImageDir() {
        return imageDir;
    }

    public void setImageDir(String imageDir) {
        this.imageDir = imageDir;
    }

    public DataSize getMaxImageSize() {
        return maxImageSize;
    }

    public void setMaxImageSize(DataSize maxImageSize) {
        this.maxImageSize = maxImageSize;
    }

    public int getMaxImagesPerProduct() {
        return maxImagesPerProduct;
    }

    public void setMaxImagesPerProduct(int maxImagesPerProduct) {
        this.maxImagesPerProduct = maxImagesPerProduct;
    }

    public int getImportMaxRows() {
        return importMaxRows;
    }

    public void setImportMaxRows(int importMaxRows) {
        this.importMaxRows = importMaxRows;
    }

    public Topics getTopics() {
        return topics;
    }

    public static class Topics {
        private String products = "smartbill.product.products";
        /** Consumed: tenant-created seeds the default units. */
        private String tenants = "smartbill.tenant.tenants";
        private int partitions = 3;
        private short replicationFactor = 1;
        private boolean create = true;

        public String getProducts() {
            return products;
        }

        public void setProducts(String products) {
            this.products = products;
        }

        public String getTenants() {
            return tenants;
        }

        public void setTenants(String tenants) {
            this.tenants = tenants;
        }

        public int getPartitions() {
            return partitions;
        }

        public void setPartitions(int partitions) {
            this.partitions = partitions;
        }

        public short getReplicationFactor() {
            return replicationFactor;
        }

        public void setReplicationFactor(short replicationFactor) {
            this.replicationFactor = replicationFactor;
        }

        public boolean isCreate() {
            return create;
        }

        public void setCreate(boolean create) {
            this.create = create;
        }
    }
}
