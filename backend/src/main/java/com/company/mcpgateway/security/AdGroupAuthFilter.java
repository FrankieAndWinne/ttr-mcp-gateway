package com.company.mcpgateway.security;

import com.company.mcpgateway.service.GroupAuthzService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

public class AdGroupAuthFilter extends OncePerRequestFilter {

    private final GroupAuthzService authzService;
    private final String groupsClaim;

    public AdGroupAuthFilter(GroupAuthzService authzService, String groupsClaim) {
        this.authzService = authzService;
        this.groupsClaim = groupsClaim;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                     FilterChain chain) throws ServletException, IOException {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwtAuth) {
            Jwt jwt = jwtAuth.getToken();
            List<String> groups = jwt.getClaimAsStringList(groupsClaim);
            if (!authzService.isAuthorized(groups)) {
                response.sendError(HttpServletResponse.SC_FORBIDDEN,
                    "User is not in an authorized AD group");
                return;
            }
            var userContext = new UserContext(
                jwt.getSubject(),
                jwt.getClaimAsString("email"),
                jwt.getClaimAsString("name"),
                groups != null ? groups : List.of()
            );
            request.setAttribute("userContext", userContext);
        }
        chain.doFilter(request, response);
    }
}
