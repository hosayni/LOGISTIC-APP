package com.smartlogistics.tracking.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getServletPath().startsWith("/api/tracking") || ("GET".equals(request.getMethod()) && request.getServletPath().matches("/api/tracking/public/[A-Za-z0-9_-]{43}(/stream)?"));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        String authorization = request.getHeader("Authorization");

        if (authorization == null
                || !authorization.startsWith("Bearer ")) {

            response.sendError(401, "Missing JWT");
            return;
        }

        Claims claims;

        try {
            claims = jwtService.validateToken(
                    authorization.substring(7));

        } catch (JwtException | IllegalArgumentException ex) {

            response.sendError(401, "Invalid JWT");
            return;
        }

        String role = claims.get("role", String.class);
        String path = request.getServletPath();
        String method = request.getMethod();

        if (role == null ||
                !Set.of("ADMIN", "CLIENT", "DRIVER").contains(role)) {

            response.sendError(403, "Access denied");
            return;
        }

        if ((path.equals("/api/tracking/delays") || path.matches("/api/tracking/shipment/[0-9]+/gps(/stream)?"))
                && !"ADMIN".equals(role)) {

            response.sendError(403, "Admin access required");
            return;
        }

        if (("POST".equals(method) && (path.equals("/api/tracking/events")
                || path.matches("/api/tracking/shipment/[0-9]+/public-token")))
                && !"ADMIN".equals(role)) {

            response.sendError(403, "Admin access required");
            return;
        }

        if ("POST".equals(method)
                && !Set.of("ADMIN", "DRIVER").contains(role)) {

            response.sendError(403, "Access denied");
            return;
        }

        request.setAttribute("userEmail", claims.getSubject());
        request.setAttribute("userRole", role);

        filterChain.doFilter(request, response);
    }
}
