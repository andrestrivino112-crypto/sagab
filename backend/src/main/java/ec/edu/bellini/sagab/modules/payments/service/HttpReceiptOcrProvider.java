package ec.edu.bellini.sagab.modules.payments.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.math.BigDecimal;

/** Adaptador opcional a un OCR institucional HTTPS: envía bytes, recibe sugerencias JSON. */
@Component
public class HttpReceiptOcrProvider implements ReceiptOcrProvider {
    private final URI endpoint;
    private final String token;
    private final ObjectMapper json;
    private final HttpClient client;
    public HttpReceiptOcrProvider(@Value("${SAGAB_OCR_ENABLED:false}") boolean enabled,
            @Value("${SAGAB_OCR_ENDPOINT:}") String endpoint,
            @Value("${SAGAB_OCR_API_TOKEN:}") String token, ObjectMapper json) {
        this.token=token;this.json=json;
        this.client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
        if(!enabled) { this.endpoint=null;return; }
        try {
            URI url=URI.create(endpoint);
            if(!"https".equals(url.getScheme()) || url.getHost()==null || url.getUserInfo()!=null
                    || url.getFragment()!=null || token.isBlank()) throw new IllegalArgumentException();
            this.endpoint=url;
        } catch(RuntimeException e) { throw new IllegalStateException("Configure un endpoint OCR HTTPS y token antes de habilitar el análisis"); }
    }
    @Override public boolean configurado() { return endpoint!=null; }
    @Override public Hints extraer(byte[] archivo,String mime) {
        if(!configurado()) throw new IllegalStateException("OCR no configurado");
        if(archivo.length==0 || archivo.length>8*1024*1024) throw new IllegalArgumentException("Comprobante fuera del límite de OCR");
        if(!java.util.Set.of("application/pdf","image/png","image/jpeg","image/webp").contains(mime)) throw new IllegalArgumentException("Formato no admitido para OCR");
        HttpRequest request=HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(10))
                .header("Content-Type",mime).header("Accept","application/json")
                .header("Authorization","Bearer "+token).POST(HttpRequest.BodyPublishers.ofByteArray(archivo)).build();
        try {
            var response=client.send(request,HttpResponse.BodyHandlers.ofInputStream());
            try(var body=response.body()) {
                byte[] bytes=body.readNBytes(65537);
                if(response.statusCode()!=200 || bytes.length>65536
                        || !response.headers().firstValue("Content-Type").orElse("").startsWith("application/json"))
                    throw new IllegalStateException("El proveedor OCR no devolvió un resultado válido");
                return parsear(bytes);
            }
        } catch(InterruptedException e) { Thread.currentThread().interrupt();throw new IllegalStateException("Análisis OCR interrumpido"); }
        catch(java.io.IOException e) { throw new IllegalStateException("No se pudo consultar el proveedor OCR"); }
    }
    Hints parsear(byte[] bytes) {
        try {
            Hints h=json.readValue(bytes,Hints.class);
            if(h.confianza()==null || h.confianza().signum()<0 || h.confianza().compareTo(BigDecimal.ONE)>0
                    || (h.importe()!=null && (h.importe().signum()<=0 || h.importe().compareTo(new BigDecimal("999999.99"))>0 || h.importe().stripTrailingZeros().scale()>2))
                    || (h.fecha()!=null && h.fecha().isAfter(LocalDate.now(ZoneId.of("America/Guayaquil")))))
                throw new IllegalArgumentException();
            if(h.referencia()!=null && (h.referencia().length()>100 || h.referencia().chars().anyMatch(Character::isISOControl))) throw new IllegalArgumentException();
            return h;
        } catch(java.io.IOException|IllegalArgumentException e) { throw new IllegalStateException("Las sugerencias OCR no cumplen el contrato"); }
    }
}
