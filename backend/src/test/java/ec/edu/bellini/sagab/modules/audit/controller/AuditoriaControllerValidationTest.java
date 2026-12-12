package ec.edu.bellini.sagab.modules.audit.controller;

import ec.edu.bellini.sagab.shared.exception.GlobalExceptionHandler;
import ec.edu.bellini.sagab.modules.audit.service.EventoSeguridadService;
import ec.edu.bellini.sagab.modules.audit.service.AuditoriaService;
import ec.edu.bellini.sagab.modules.audit.repository.AuditoriaRepository;
import ec.edu.bellini.sagab.shared.web.ClientIpResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.validation.beanvalidation.MethodValidationInterceptor;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuditoriaControllerValidationTest {

    private MockMvc mvc;
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        AuditoriaController controller = new AuditoriaController(new AuditoriaService(new AuditoriaRepository(jdbc)));
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        ProxyFactory proxy = new ProxyFactory(controller);
        proxy.addAdvice(new MethodValidationInterceptor((jakarta.validation.Validator) validator));
        AuditoriaController controllerValidado = (AuditoriaController) proxy.getProxy();
        mvc = MockMvcBuilders.standaloneSetup(controllerValidado)
                .setControllerAdvice(new GlobalExceptionHandler(
                        mock(EventoSeguridadService.class), new ClientIpResolver("")))
                .build();
    }

    @Test
    void rechazaPaginaNegativaAntesDeConsultarLaBase() throws Exception {
        mvc.perform(get("/api/auditoria/cambios").param("pagina", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").isNotEmpty());
        verifyNoInteractions(jdbc);
    }

    @Test
    void rechazaTamanoFueraDelLimite() throws Exception {
        mvc.perform(get("/api/auditoria/eventos").param("tamano", "201"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").isNotEmpty());
        verifyNoInteractions(jdbc);
    }
}
