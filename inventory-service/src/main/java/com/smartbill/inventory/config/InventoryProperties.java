package com.smartbill.inventory.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** {@code smartbill.inventory.*}. */
@ConfigurationProperties(prefix = "smartbill.inventory")
public class InventoryProperties {

    /** Default lifetime of a stock reservation (the billing saga must commit or release before). */
    private Duration reservationTtl = Duration.ofMinutes(15);
    private Duration reservationExpiryInterval = Duration.ofSeconds(30);
    private final Topics topics = new Topics();

    public Duration getReservationTtl() {
        return reservationTtl;
    }

    public void setReservationTtl(Duration reservationTtl) {
        this.reservationTtl = reservationTtl;
    }

    public Duration getReservationExpiryInterval() {
        return reservationExpiryInterval;
    }

    public void setReservationExpiryInterval(Duration reservationExpiryInterval) {
        this.reservationExpiryInterval = reservationExpiryInterval;
    }

    public Topics getTopics() {
        return topics;
    }

    public static class Topics {
        private String stock = "smartbill.inventory.stock";
        private String reservations = "smartbill.inventory.reservations";
        /** Consumed. */
        private String products = "smartbill.product.products";
        private String shops = "smartbill.tenant.shops";
        private int partitions = 3;
        private short replicationFactor = 1;
        private boolean create = true;

        public String getStock() {
            return stock;
        }

        public void setStock(String stock) {
            this.stock = stock;
        }

        public String getReservations() {
            return reservations;
        }

        public void setReservations(String reservations) {
            this.reservations = reservations;
        }

        public String getProducts() {
            return products;
        }

        public void setProducts(String products) {
            this.products = products;
        }

        public String getShops() {
            return shops;
        }

        public void setShops(String shops) {
            this.shops = shops;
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
