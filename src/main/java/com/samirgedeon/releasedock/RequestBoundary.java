package com.samirgedeon.releasedock;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class RequestBoundary extends OncePerRequestFilter {
  private record Attempts(int count, long expires) {}

  private final Map<String, Attempts> attempts = new HashMap<>();

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    if (request.getRequestURI().startsWith("/api/auth/") && request.getMethod().equals("POST")) {
      long now = System.currentTimeMillis();
      synchronized (attempts) {
        attempts.entrySet().removeIf(e -> e.getValue().expires() < now);
        var current = attempts.getOrDefault(request.getRemoteAddr(), new Attempts(0, now + 900000));
        if (current.count() >= 20
            || (!attempts.containsKey(request.getRemoteAddr()) && attempts.size() >= 10000)) {
          error(response, 429, "Too many attempts. Try again later.");
          return;
        }
        attempts.put(request.getRemoteAddr(), new Attempts(current.count() + 1, current.expires()));
      }
    }
    if (Set.of("POST", "PUT", "PATCH", "DELETE").contains(request.getMethod())) {
      byte[] body = request.getInputStream().readNBytes(65537);
      if (body.length > 65536) {
        error(response, 413, "Request is limited to 64 KiB.");
        return;
      }
      var wrapped =
          new HttpServletRequestWrapper(request) {
            @Override
            public ServletInputStream getInputStream() {
              var bytes = new ByteArrayInputStream(body);
              return new ServletInputStream() {
                public boolean isFinished() {
                  return bytes.available() == 0;
                }

                public boolean isReady() {
                  return true;
                }

                public void setReadListener(ReadListener listener) {
                  throw new UnsupportedOperationException();
                }

                public int read() {
                  return bytes.read();
                }

                public int read(byte[] b, int off, int len) {
                  return bytes.read(b, off, len);
                }
              };
            }

            @Override
            public BufferedReader getReader() {
              return new BufferedReader(
                  new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
            }
          };
      chain.doFilter(wrapped, response);
      return;
    }
    chain.doFilter(request, response);
  }

  private static void error(HttpServletResponse response, int status, String message)
      throws IOException {
    response.setStatus(status);
    response.setContentType("application/json");
    response.getWriter().write("{\"message\":\"" + message + "\"}");
  }
}
