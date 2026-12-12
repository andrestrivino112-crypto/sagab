package ec.edu.bellini.sagab.modules.payments.service;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Extraer indicios nunca acredita recepción de dinero ni cambia un estado financiero. */
public interface ReceiptOcrProvider {
    record Hints(BigDecimal importe, LocalDate fecha, String referencia, BigDecimal confianza) {}
    boolean configurado();
    Hints extraer(byte[] archivo, String mime);
}
