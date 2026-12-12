package com.smartbill.auth.service;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Who is calling: the client IP (resolved by Tomcat's RemoteIpValve from X-Forwarded-For set by the
 * trusted gateway; see server.forward-headers-strategy) and the User-Agent.
 */
public record ClientInfo(String ip, String userAgent) {

    public static ClientInfo from(HttpServletRequest request) {
        return new ClientInfo(request.getRemoteAddr(), request.getHeader("User-Agent"));
    }
}
