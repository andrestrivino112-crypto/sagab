package ec.edu.bellini.sagab.controller;

import ec.edu.bellini.sagab.modules.reports.dto.request.ConsultaDashboardRequest;
import ec.edu.bellini.sagab.modules.payments.dto.request.FinanzasRequests;

import ec.edu.bellini.sagab.modules.reports.dto.response.DashboardResponses;

import ec.edu.bellini.sagab.modules.payments.controller.FinanzasController;
import ec.edu.bellini.sagab.modules.reports.controller.DashboardController;
import ec.edu.bellini.sagab.modules.students.controller.EstudianteController;

import ec.edu.bellini.sagab.modules.reports.service.DashboardService;
import ec.edu.bellini.sagab.modules.students.service.EstudianteService;
import ec.edu.bellini.sagab.modules.payments.service.FinanzasService;
import ec.edu.bellini.sagab.modules.students.service.MatriculaPdfService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringJUnitConfig(AdminEndpointSecurityTest.Config.class)
class AdminEndpointSecurityTest {

    @Configuration
    @EnableMethodSecurity
    static class Config {
        @Bean DashboardService dashboardService() { return mock(DashboardService.class); }
        @Bean EstudianteService estudianteService() { return mock(EstudianteService.class); }
        @Bean MatriculaPdfService matriculaPdfService() { return mock(MatriculaPdfService.class); }
        @Bean FinanzasService finanzasService() { return mock(FinanzasService.class); }
        @Bean DashboardController dashboardController(DashboardService service) { return new DashboardController(service); }
        @Bean EstudianteController estudianteController(EstudianteService service, MatriculaPdfService pdf) {
            return new EstudianteController(service, pdf);
        }
        @Bean FinanzasController finanzasController(FinanzasService service) { return new FinanzasController(service); }
    }

    @Autowired private DashboardController dashboard;
    @Autowired private DashboardService dashboardService;
    @Autowired private EstudianteController estudiantes;
    @Autowired private EstudianteService estudianteService;
    @Autowired private MatriculaPdfService matriculaPdfService;
    @Autowired private FinanzasController finanzas;
    @Autowired private FinanzasService finanzasService;

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminPuedeConsultarEndpointsAdministrativos() {
        when(dashboardService.administrativo(any(Authentication.class), any(ConsultaDashboardRequest.class))).thenReturn(
                new DashboardResponses.ResumenAdministrativo(null, 0, List.of(), 0, 0, List.of(), 0, List.of()));
        when(estudianteService.matriculadosPeriodoActivo()).thenReturn(List.of());
        when(matriculaPdfService.generar(1L)).thenReturn(new byte[]{1, 2, 3});
        when(finanzasService.valoresPendientes()).thenReturn(List.of());

        assertDoesNotThrow(() -> dashboard.administrativo(org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication(), new ConsultaDashboardRequest(null)));
        assertDoesNotThrow(() -> estudiantes.matriculados());
        assertDoesNotThrow(() -> estudiantes.fichaMatricula(1L));
        assertDoesNotThrow(() -> finanzas.pendientes());
        assertDoesNotThrow(() -> finanzas.notificarPendiente(1L,
                new FinanzasRequests.NotificacionValorPendienteRequest("Recordatorio")));
    }

    @Test
    @WithMockUser(roles = "DOCENTE")
    void docenteNoPuedeConsultarEndpointsAdministrativos() {
        Authentication auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        assertThrows(AccessDeniedException.class, () -> dashboard.administrativo(auth, new ConsultaDashboardRequest(null)));
        assertThrows(AccessDeniedException.class, () -> estudiantes.matriculados());
        assertThrows(AccessDeniedException.class, () -> estudiantes.fichaMatricula(1L));
        assertThrows(AccessDeniedException.class, () -> finanzas.pendientes());
        assertThrows(AccessDeniedException.class, () -> finanzas.notificarPendiente(1L,
                new FinanzasRequests.NotificacionValorPendienteRequest("Recordatorio")));
    }

    @Test
    @WithMockUser(roles = "REPRESENTANTE")
    void representanteNoPuedeConsultarEndpointsAdministrativos() {
        Authentication auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        assertThrows(AccessDeniedException.class, () -> dashboard.administrativo(auth, new ConsultaDashboardRequest(null)));
        assertThrows(AccessDeniedException.class, () -> estudiantes.matriculados());
        assertThrows(AccessDeniedException.class, () -> estudiantes.fichaMatricula(1L));
        assertThrows(AccessDeniedException.class, () -> finanzas.pendientes());
        assertThrows(AccessDeniedException.class, () -> finanzas.notificarPendiente(1L,
                new FinanzasRequests.NotificacionValorPendienteRequest("Recordatorio")));
    }
}
