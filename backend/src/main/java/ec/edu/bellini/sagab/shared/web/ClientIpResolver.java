package ec.edu.bellini.sagab.shared.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;

/**
 * Resuelve la IP pública sin confiar ciegamente en headers manipulables.
 *
 * <p>CF-Connecting-IP/X-Forwarded-For solo se aceptan cuando la conexión inmediata
 * procede de un proxy incluido explícitamente en {@code SAGAB_TRUSTED_PROXY_CIDRS}.
 * En cualquier otro caso se conserva {@link HttpServletRequest#getRemoteAddr()}.</p>
 */
@Component
public class ClientIpResolver {

    private final List<IpAddressMatcher> proxiesConfiables;

    public ClientIpResolver(
            @Value("${sagab.seguridad.proxies-confiables:${SAGAB_TRUSTED_PROXY_CIDRS:127.0.0.1/32,::1/128}}")
            String cidrs) {
        this.proxiesConfiables = Arrays.stream(cidrs == null ? new String[0] : cidrs.split(","))
                .map(String::trim)
                .filter(valor -> !valor.isBlank())
                .map(IpAddressMatcher::new)
                .toList();
    }

    public String resolver(HttpServletRequest request) {
        String remota = ipValida(request.getRemoteAddr());
        if (remota == null) return null;
        if (!esProxyConfiable(remota)) return remota;

        String cloudflare = ipValida(request.getHeader("CF-Connecting-IP"));
        if (cloudflare != null) return cloudflare;

        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null) {
            String[] cadena = forwarded.split(",");
            // proxy_add_x_forwarded_for agrega cada salto a la derecha. Recorrer al revés e
            // ignorar solo proxies explícitamente confiables evita aceptar un prefijo inyectado
            // por el cliente a la izquierda de su IP real.
            for (int i = cadena.length - 1; i >= 0; i--) {
                String valida = ipValida(cadena[i]);
                if (valida != null && !esProxyConfiable(valida)) return valida;
            }
        }
        return remota;
    }

    private boolean esProxyConfiable(String ip) {
        return proxiesConfiables.stream().anyMatch(matcher -> matcher.matches(ip));
    }

    private String ipValida(String valor) {
        if (valor == null) return null;
        String limpio = valor.trim();
        // Impide resolución DNS: una IP literal solo necesita hex, dígitos, punto y dos puntos.
        if (limpio.isBlank() || !limpio.matches("[0-9A-Fa-f:.]{2,45}")) return null;
        try {
            return InetAddress.getByName(limpio).getHostAddress();
        } catch (UnknownHostException e) {
            return null;
        }
    }
}
