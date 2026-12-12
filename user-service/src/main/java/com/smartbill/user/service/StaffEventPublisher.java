package com.smartbill.user.service;

import com.smartbill.common.outbox.OutboxEventPublisher;
import com.smartbill.common.security.SmartBillRole;
import com.smartbill.common.util.DateTimeUtils;
import com.smartbill.user.config.UserProperties;
import com.smartbill.user.domain.StaffMember;
import com.smartbill.user.domain.StaffStatus;
import com.smartbill.user.events.UserEvents;
import org.springframework.stereotype.Component;

import java.util.List;

/** Outbox events for staff; keyed by user ID so the auth service sees them in order. */
@Component
public class StaffEventPublisher {

    private final OutboxEventPublisher outbox;
    private final UserProperties properties;

    public StaffEventPublisher(OutboxEventPublisher outbox, UserProperties properties) {
        this.outbox = outbox;
        this.properties = properties;
    }

    public void invited(StaffMember staff, java.util.Set<String> customPermissions, String invitedBy) {
        String userId = staff.getId().toString();
        outbox.publish(properties.getTopics().getStaff(), "staff", userId, UserEvents.STAFF_INVITED, 1, staff.getTenantId(),
                new UserEvents.StaffInvited(userId, staff.getTenantId(), staff.getFullName(), staff.getEmail(),
                        staff.getPhone(), roles(staff), shops(staff), List.copyOf(customPermissions), invitedBy,
                        DateTimeUtils.nowUtc()));
    }

    public void accessChanged(StaffMember staff, java.util.Set<String> customPermissions) {
        String userId = staff.getId().toString();
        outbox.publish(properties.getTopics().getStaff(), "staff", userId, UserEvents.ACCESS_CHANGED, 1, staff.getTenantId(),
                new UserEvents.AccessChanged(userId, staff.getTenantId(), roles(staff), shops(staff),
                        List.copyOf(customPermissions), staff.getStatus() != StaffStatus.DISABLED, DateTimeUtils.nowUtc()));
    }

    private static List<String> roles(StaffMember staff) {
        return staff.getRoles().stream().sorted().map(SmartBillRole::name).toList();
    }

    private static List<String> shops(StaffMember staff) {
        return staff.getShopIds().stream().sorted().toList();
    }
}
