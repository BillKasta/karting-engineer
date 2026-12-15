package com.kartingengineer.app.config;

import com.kartingengineer.app.service.DashboardModeService;
import com.kartingengineer.app.service.TimingProviderManager;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
public class SimulationModeFilter
        extends OncePerRequestFilter {

    private static final List<String> SIMULATION_PATHS =
            List.of(
                    "/api/simulation",
                    "/api/pits",
                    "/api/my-team",
                    "/api/stints",
                    "/api/karts",
                    "/api/race/configuration",
                    "/api/timing"
            );

    private final DashboardModeService dashboardModeService;

    private final TimingProviderManager timingProviderManager;

    public SimulationModeFilter(
            DashboardModeService dashboardModeService,
            TimingProviderManager timingProviderManager) {

        this.dashboardModeService = dashboardModeService;

        this.timingProviderManager = timingProviderManager;
    }

    @Override
    protected boolean shouldNotFilter(
            HttpServletRequest request) {

        String path = request.getRequestURI()
                .substring(request.getContextPath().length());

        return SIMULATION_PATHS.stream()
                .noneMatch(prefix ->
                        path.equals(prefix)
                                || path.startsWith(prefix + "/")
                );
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        synchronized (timingProviderManager.getRaceLock()) {

            if (dashboardModeService.isLiveMode()) {

                response.setStatus(
                        HttpServletResponse.SC_CONFLICT
                );

                response.setContentType(
                        "application/json"
                );

                response.setCharacterEncoding("UTF-8");

                response.getWriter().write(
                        """
                        {
                            "status": 409,
                            "message": "Simulation API is unavailable in Live Mode"
                        }
                        """
                );

                return;
            }

            filterChain.doFilter(
                    request,
                    response
            );
        }
    }
}