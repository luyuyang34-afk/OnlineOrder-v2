package com.laioffer.onlineorder.observability;


import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;


/**
 * One structured access-log line per API request: method, path, status, duration and a request id.
 * Runs before Spring Security, so rejected requests (401/403) are logged too. The request id is put in
 * the MDC (every log line of the request carries it) and returned in the X-Request-Id header.
 * With the "prod" profile the logs are JSON (ECS format), so CloudWatch Logs Insights can compute
 * p95 latency and error rates per path.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLoggingFilter extends OncePerRequestFilter {


    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    private static final Pattern SAFE_REQUEST_ID = Pattern.compile("[A-Za-z0-9-]{1,64}");
    private static final Logger accessLog = LoggerFactory.getLogger("http.access");


    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String incoming = request.getHeader(REQUEST_ID_HEADER);
        String requestId = incoming != null && SAFE_REQUEST_ID.matcher(incoming).matches()
                ? incoming
                : UUID.randomUUID().toString();
        long start = System.nanoTime();
        MDC.put("request_id", requestId);
        response.setHeader(REQUEST_ID_HEADER, requestId);
        try {
            chain.doFilter(request, response);
        } finally {
            double durationMs = Math.round((System.nanoTime() - start) / 10_000.0) / 100.0;
            int status = response.getStatus();
            accessLog.atInfo()
                    .addKeyValue("http_method", request.getMethod())
                    .addKeyValue("url_path", request.getRequestURI())
                    .addKeyValue("http_status", status)
                    .addKeyValue("duration_ms", durationMs)
                    .log("{} {} {} {}ms", request.getMethod(), request.getRequestURI(), status, durationMs);
            MDC.remove("request_id");
        }
    }


    /** Skip health checks and static files: they would drown out the API traffic. */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/actuator/health")
                || path.startsWith("/assets/")
                || path.equals("/")
                || path.equals("/index.html")
                || path.matches("/[^/]+\\.(svg|png|ico|json|js|css)");
    }
}
