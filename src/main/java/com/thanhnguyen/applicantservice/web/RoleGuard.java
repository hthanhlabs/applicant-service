package com.thanhnguyen.applicantservice.web;

import com.thanhnguyen.applicantservice.exception.ApplicantExceptions.AccessDeniedException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.UUID;

@Component
public class RoleGuard {

    private static final String ROLE_ADMIN = "ROLE_ADMIN";

    @SuppressWarnings("unchecked")
    private Set<String> getRoles(HttpServletRequest request) {
        Set<String> roles = (Set<String>) request.getAttribute(RoleHeaderFilter.ATTR_ROLES);
        return roles == null ? Set.of() : roles;
    }

    public boolean isAdmin(HttpServletRequest request) {
        return getRoles(request).contains(ROLE_ADMIN);
    }

    public UUID requireCallerUserId(HttpServletRequest request) {
        UUID userId = (UUID) request.getAttribute(RoleHeaderFilter.ATTR_USER_ID);
        if (userId == null) {
            throw new AccessDeniedException("Khong xac dinh duoc nguoi dung goi");
        }
        return userId;
    }

    public void requireAdmin(HttpServletRequest request) {
        if (!isAdmin(request)) {
            throw new AccessDeniedException("Chi ROLE_ADMIN duoc phep thao tac danh sach ho so ung vien");
        }
    }

    public boolean canAccess(UUID callerUserId, boolean callerIsAdmin, UUID ownerUserId) {
        return callerIsAdmin || (callerUserId != null && callerUserId.equals(ownerUserId));
    }

    public void requireSelfOrAdmin(UUID callerUserId, boolean callerIsAdmin, UUID ownerUserId) {
        if (!canAccess(callerUserId, callerIsAdmin, ownerUserId)) {
            throw new AccessDeniedException("Ban khong co quyen truy cap ho so ung vien nay");
        }
    }

    public void requireSelfOrAdmin(HttpServletRequest request, UUID ownerUserId) {
        UUID callerUserId = (UUID) request.getAttribute(RoleHeaderFilter.ATTR_USER_ID);
        requireSelfOrAdmin(callerUserId, isAdmin(request), ownerUserId);
    }
}
