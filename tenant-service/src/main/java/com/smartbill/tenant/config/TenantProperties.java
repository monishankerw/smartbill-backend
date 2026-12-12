package com.smartbill.tenant.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code smartbill.tenant.*}: topic names and creation. */
@ConfigurationProperties(prefix = "smartbill.tenant")
public class TenantProperties {

    private final Topics topics = new Topics();

    public Topics getTopics() {
        return topics;
    }

    public static class Topics {
        /** Consumed. */
        private String userRegistered = "smartbill.auth.user-registered";
        private String tenants = "smartbill.tenant.tenants";
        private String shops = "smartbill.tenant.shops";
        private int partitions = 3;
        private short replicationFactor = 1;
        private boolean create = true;

        public String getUserRegistered() {
            return userRegistered;
        }

        public void setUserRegistered(String userRegistered) {
            this.userRegistered = userRegistered;
        }

        public String getTenants() {
            return tenants;
        }

        public void setTenants(String tenants) {
            this.tenants = tenants;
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
