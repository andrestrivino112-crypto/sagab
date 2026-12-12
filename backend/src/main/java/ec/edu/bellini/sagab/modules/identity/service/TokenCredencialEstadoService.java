package ec.edu.bellini.sagab.modules.identity.service;

import ec.edu.bellini.sagab.modules.identity.repository.TokenCredencialRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Service
public class TokenCredencialEstadoService {

    private final TokenCredencialRepository tokens;

    public TokenCredencialEstadoService(TokenCredencialRepository tokens) {
        this.tokens = tokens;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void enviado(Long idToken) {
        tokens.marcarEnviado(idToken);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fallido(Long idToken) {
        tokens.marcarFallido(idToken, OffsetDateTime.now(ZoneOffset.UTC));
    }
}
