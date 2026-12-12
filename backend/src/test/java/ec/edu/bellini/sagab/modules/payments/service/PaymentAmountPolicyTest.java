package ec.edu.bellini.sagab.modules.payments.service;

import ec.edu.bellini.sagab.modules.payments.entity.ObligacionPago;
import ec.edu.bellini.sagab.modules.payments.entity.Rubro;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PaymentAmountPolicyTest {
    private ObligacionPago obligacion(String tarifa,String valor) {
        var rubro=new Rubro();rubro.setTipo(Rubro.TipoRubro.OTRO);rubro.setValor(new BigDecimal(tarifa));
        var obligacion=new ObligacionPago();obligacion.setRubro(rubro);obligacion.setValor(new BigDecimal(valor));return obligacion;
    }
    @Test void permiteDeclaracionInicialDeUnMotivoVariableSinPagos() {
        assertTrue(FinanzasService.admiteImporteInicial(obligacion("0","0"),false));
    }
    @Test void familiaNoPuedeAumentarUnCargoYaDefinidoNiUnaTarifaFija() {
        assertFalse(FinanzasService.admiteImporteInicial(obligacion("0","20"),false));
        assertFalse(FinanzasService.admiteImporteInicial(obligacion("45","45"),false));
        assertFalse(FinanzasService.admiteImporteInicial(obligacion("0","0"),true));
    }
}
