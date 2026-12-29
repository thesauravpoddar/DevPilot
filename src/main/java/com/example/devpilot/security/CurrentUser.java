package com.example.devpilot.security;

import com.example.devpilot.Exceptions.UnauthorizedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component

/// gives the information about the currently authenticated user
public class CurrentUser {

    public AppUserPrincipal require() {
        Authentication auth = SecurityContextHolder
                .getContext()
                .getAuthentication();
        if (auth == null ||
                !(auth.getPrincipal() instanceof AppUserPrincipal principal)) {
            throw new UnauthorizedException("Unauthorized");
        }
        return principal;
    }

}
