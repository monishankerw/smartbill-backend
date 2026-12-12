package com.smartbill.user.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code smartbill.user.*}: topic names. */
@ConfigurationProperties(prefix = "smartbill.user")
public class UserProperties {

    private final Topics topics = new Topics();

    public Topics getTopics() {
        return topics;
    }

    public static class Topics {
        private String staff = "smartbill.user.staff";
        /** Consumed. */
        private String userRegistered = "smartbill.auth.user-registered";
        private String authCredentials = "smartbill.auth.credentials";
        private String shops = "smartbill.tenant.shops";
        private int partitions = 3;
        private short replicationFactor = 1;
        private boolean create = true;

        public String getStaff() {
            return staff;
        }

        public void setStaff(String staff) {
            this.staff = staff;
        }

        public String getUserRegistered() {
            return userRegistered;
        }

        public void setUserRegistered(String userRegistered) {
            this.userRegistered = userRegistered;
        }

        public String getAuthCredentials() {
            return authCredentials;
        }

        public void setAuthCredentials(String authCredentials) {
            this.authCredentials = authCredentials;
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
