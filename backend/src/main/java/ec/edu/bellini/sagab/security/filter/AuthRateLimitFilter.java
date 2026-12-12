package ec.edu.bellini.sagab.security.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.bellini.sagab.shared.web.ClientIpResolver;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Límite defensivo y acotado por IP para endpoints públicos de identidad.
 *
 * <p>Este almacenamiento es deliberadamente local y tiene un máximo de entradas: protege una
 * instancia y evita crecimiento de memoria provocado por un atacante. Para varias réplicas se
 * debe complementar con Redis/gateway y, en Internet, con el rate limit del proveedor perimetral.</p>
 */
@Component
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final int MAX_BUCKETS = 10_000;
    private static final long CLEANUP_EVERY = 256;

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final Object altaBucket = new Object();
    private final AtomicLong solicitudes = new AtomicLong();
    private final ClientIpResolver clientIpResolver;
    private final ObjectMapper objectMapper;
    private final long ventanaMillis;
    private final int maxLogin;
    private final int maxCredenciales;

    @Autowired
    public AuthRateLimitFilter(
            ClientIpResolver clientIpResolver,
            ObjectMapper objectMapper,
            @Value("${sagab.seguridad.rate-limit.ventana-segundos:60}") long ventanaSegundos,
            @Value("${sagab.seguridad.rate-limit.login-intentos:10}") int maxLogin,
            @Value("${sagab.seguridad.rate-limit.credenciales-intentos:20}")
            int maxCredenciales) {
        if (ventanaSegundos < 1 || ventanaSegundos > 3600
                || maxLogin < 1 || maxLogin > 1000
                || maxCredenciales < 1 || maxCredenciales > 1000) {
            throw new IllegalArgumentException("Configuración de rate limit fuera de rango");
        }
        this.clientIpResolver = clientIpResolver;
        this.objectMapper = objectMapper;
        this.ventanaMillis = Math.multiplyExact(ventanaSegundos, 1000L);
        this.maxLogin = maxLogin;
        this.maxCredenciales = maxCredenciales;
    }

    AuthRateLimitFilter(ClientIpResolver clientIpResolver, ObjectMapper objectMapper) {
        this(clientIpResolver, objectMapper, 60, 10, 20);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!"POST".equalsIgnoreCase(request.getMethod())) return true;
        String ruta = request.getRequestURI();
        return !("/api/auth/login".equals(ruta)
                || "/api/auth/recuperacion/solicitar".equals(ruta)
                || "/api/auth/recuperacion/completar".equals(ruta)
                || "/api/auth/activacion/completar".equals(ruta));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        Limite limite = limite(request.getRequestURI());
        String ip = clientIpResolver.resolver(request);
        String clave = request.getRequestURI() + '|' + (ip == null ? "desconocida" : ip);
        long ahora = System.currentTimeMillis();
        if (solicitudes.incrementAndGet() % CLEANUP_EVERY == 0) limpiarExpirados(ahora);

        Resultado resultado = consumir(clave, limite, ahora);
        if (!resultado.permitido()) {
            escribir429(response, resultado.retryAfterSeconds());
            return;
        }
        chain.doFilter(request, response);
    }

    private Resultado consumir(String clave, Limite limite, long ahora) {
        if (!buckets.containsKey(clave)) {
            // La sección crítica hace que el límite sea estricto incluso si miles de IP nuevas
            // llegan simultáneamente; ConcurrentHashMap por sí solo permitiría sobrepasarlo.
            synchronized (altaBucket) {
                if (!buckets.containsKey(clave)) {
                    if (buckets.size() >= MAX_BUCKETS) limpiarExpirados(ahora);
                    if (buckets.size() >= MAX_BUCKETS) return new Resultado(false, 60);
                    buckets.put(clave, new Bucket(ahora, 1, limite.ventanaMillis()));
                    return new Resultado(true, 1);
                }
            }
        }

        AtomicBoolean permitido = new AtomicBoolean();
        AtomicLong reintento = new AtomicLong(1);
        buckets.compute(clave, (ignorada, actual) -> {
            if (actual == null || ahora - actual.inicioMillis() >= limite.ventanaMillis()) {
                permitido.set(true);
                return new Bucket(ahora, 1, limite.ventanaMillis());
            }
            long restante = Math.max(1,
                    (actual.ventanaMillis() - (ahora - actual.inicioMillis()) + 999) / 1000);
            reintento.set(restante);
            if (actual.intentos() >= limite.maximo()) return actual;
            permitido.set(true);
            return new Bucket(actual.inicioMillis(), actual.intentos() + 1, actual.ventanaMillis());
        });
        return new Resultado(permitido.get(), reintento.get());
    }

    private Limite limite(String ruta) {
        if ("/api/auth/recuperacion/solicitar".equals(ruta)) {
            return new Limite(Math.min(5, maxCredenciales), 15 * 60_000L);
        }
        if ("/api/auth/login".equals(ruta)) {
            return new Limite(maxLogin, ventanaMillis);
        }
        return new Limite(maxCredenciales, ventanaMillis);
    }

    private void limpiarExpirados(long ahora) {
        buckets.entrySet().removeIf(entry ->
                ahora - entry.getValue().inicioMillis() >= entry.getValue().ventanaMillis());
    }

    private void escribir429(HttpServletResponse response, long retryAfter) throws IOException {
        response.setStatus(429);
        response.setHeader("Retry-After", Long.toString(retryAfter));
        response.setCharacterEncoding("UTF-8");
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", OffsetDateTime.now().toString());
        body.put("status", 429);
        body.put("mensaje", "Demasiadas solicitudes. Intente nuevamente más tarde.");
        objectMapper.writeValue(response.getWriter(), body);
    }

    int numeroBuckets() {
        return buckets.size();
    }

    private record Bucket(long inicioMillis, int intentos, long ventanaMillis) {}
    private record Limite(int maximo, long ventanaMillis) {}
    private record Resultado(boolean permitido, long retryAfterSeconds) {}
}
