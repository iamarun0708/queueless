package app.queueless;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.springframework.web.filter.OncePerRequestFilter;

/** Bound the cost of anonymous joins. Proxy headers are never used as client identity. */
class JoinLimits extends OncePerRequestFilter {
    private record Window(long start, int count) {}
    private final Map<String, Window> clients = new HashMap<>();
    private static final long MINUTE = TimeUnit.MINUTES.toNanos(1);

    private synchronized boolean admit(String address) {
        long now = System.nanoTime();
        var window = clients.get(address);
        if (window == null || now - window.start >= MINUTE) {
            if (clients.size() >= 4096) {
                clients.values().removeIf(w -> now - w.start >= MINUTE);
                if (clients.size() >= 4096 && window == null) return false;
            }
            window = new Window(now, 0);
        }
        if (window.count >= 60) return false;
        clients.put(address, new Window(window.start, window.count + 1));
        return true;
    }

    @Override protected boolean shouldNotFilter(HttpServletRequest req) {
        return !req.getMethod().equals("POST");
    }

    @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        long length = req.getContentLengthLong();
        if (length < 0 || length > 4096) {
            res.setStatus(length < 0 ? 411 : 413);
            res.setContentType("application/json");
            res.getWriter().write("{\"error\":\"Send a request with a content length of at most 4096 bytes.\"}");
        } else if (!admit(req.getRemoteAddr())) {
            res.setStatus(429);
            res.setHeader("Retry-After", "60");
            res.setContentType("application/json");
            res.getWriter().write("{\"error\":\"Too many joins. Try again in one minute.\"}");
        } else {
            chain.doFilter(req, res);
        }
    }
}
