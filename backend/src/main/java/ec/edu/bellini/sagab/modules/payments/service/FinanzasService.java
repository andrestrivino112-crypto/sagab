package ec.edu.bellini.sagab.modules.payments.service;

import ec.edu.bellini.sagab.modules.payments.dto.request.FinanzasRequests;
import ec.edu.bellini.sagab.modules.payments.dto.response.FinanzasResponses;

import ec.edu.bellini.sagab.modules.notifications.dto.request.MensajeRequests;

import ec.edu.bellini.sagab.modules.notifications.service.EmailService;
import ec.edu.bellini.sagab.modules.notifications.service.MensajeService;
import ec.edu.bellini.sagab.modules.notifications.service.NotificacionService;
import ec.edu.bellini.sagab.modules.storage.service.FileValidationService;
import ec.edu.bellini.sagab.modules.storage.service.StorageService;
import ec.edu.bellini.sagab.modules.students.service.EstudianteService;


import ec.edu.bellini.sagab.modules.students.entity.Estudiante;
import ec.edu.bellini.sagab.modules.notifications.entity.Notificacion;
import ec.edu.bellini.sagab.modules.payments.entity.ObligacionPago;
import ec.edu.bellini.sagab.modules.payments.entity.Pago;
import ec.edu.bellini.sagab.modules.payments.entity.Rubro;
import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import ec.edu.bellini.sagab.modules.students.repository.EstudianteRepository;
import ec.edu.bellini.sagab.modules.payments.repository.ObligacionPagoRepository;
import ec.edu.bellini.sagab.modules.payments.repository.PagoRepository;
import ec.edu.bellini.sagab.modules.academic.repository.PeriodoAcademicoRepository;
import ec.edu.bellini.sagab.modules.payments.repository.RubroRepository;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class FinanzasService {

    private final ObligacionPagoRepository obligaciones;
    private final PagoRepository pagos;
    private final UsuarioRepository usuarios;
    private final EstudianteRepository estudiantes;
    private final RubroRepository rubros;
    private final PeriodoAcademicoRepository periodos;
    private final EstudianteService estudianteService;
    private final StorageService storage;
    private final FileValidationService validacion;
    private final NotificacionService notificacionService;
    private final MensajeService mensajeService;
    private final EmailService emailService;
    private final long maxBytesComprobante;
    private final PaymentEvents paymentEvents;
    private final PensionCharges pensionCharges;
    private final ReceiptAnalysisService receiptAnalysis;
    private final SecureRandom random = new SecureRandom();

    public FinanzasService(ObligacionPagoRepository obligaciones, PagoRepository pagos,
                           UsuarioRepository usuarios, EstudianteRepository estudiantes,
                           RubroRepository rubros, PeriodoAcademicoRepository periodos,
                           EstudianteService estudianteService,
                           StorageService storage, FileValidationService validacion,
                           NotificacionService notificacionService, MensajeService mensajeService,
                           EmailService emailService, PaymentEvents paymentEvents, PensionCharges pensionCharges,
                           ReceiptAnalysisService receiptAnalysis,
                           @Value("${sagab.uploads.max-mb-comprobante}") long maxMbComprobante) {
        this.obligaciones = obligaciones;
        this.pagos = pagos;
        this.usuarios = usuarios;
        this.estudiantes = estudiantes;
        this.rubros = rubros;
        this.periodos = periodos;
        this.estudianteService = estudianteService;
        this.storage = storage;
        this.validacion = validacion;
        this.notificacionService = notificacionService;
        this.mensajeService = mensajeService;
        this.emailService = emailService;
        this.paymentEvents = paymentEvents;
        this.pensionCharges = pensionCharges;
        this.receiptAnalysis = receiptAnalysis;
        this.maxBytesComprobante = maxMbComprobante * 1024 * 1024;
    }

    /** Motivos de pago disponibles (rubros del año lectivo vigente) — selector del Portal Familiar. */
    @Transactional(readOnly = true)
    public List<FinanzasResponses.RubroResponse> rubrosDisponibles() {
        List<Rubro> lista = periodos.findFirstByActivoTrueOrderByFechaInicioDesc()
                .map(p -> rubros.findByAnioLectivoOrderByNombreAsc(p.getAnioLectivo()))
                .orElseGet(rubros::findAll);
        return lista.stream()
                .map(r -> new FinanzasResponses.RubroResponse(r.getId(), r.getNombre(), r.getTipo().name(), r.getValor()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FinanzasResponses.ObligacionResponse> porEstudiante(Long idEstudiante, Authentication auth) {
        if (!estudianteService.esPropio(idEstudiante, auth)) {
            throw new AccessDeniedException("No autorizado para consultar este estudiante");
        }
        List<ObligacionPago> obligacionesEstudiante = obligaciones.findByEstudianteIdOrderByFechaVencimientoDesc(idEstudiante);
        List<Long> idsObligacion = obligacionesEstudiante.stream().map(ObligacionPago::getId).toList();
        Map<Long, List<Pago>> pagosPorObligacion = pagos.findByObligacionIdInOrderByFechaPagoDesc(idsObligacion)
                .stream()
                .collect(Collectors.groupingBy(p -> p.getObligacion().getId()));

        return obligacionesEstudiante.stream()
                .map(o -> toResponse(o, pagosPorObligacion.getOrDefault(o.getId(), List.of())))
                .toList();
    }

    /**
     * Transiciona a VENCIDO las obligaciones PENDIENTE cuya fecha de vencimiento ya pasó —
     * llamado por ObligacionVencidaScheduler. Sin este job, EstadoPago.VENCIDO no lo asignaba
     * ningún código y el KPI "estudiantes en mora" del Dashboard quedaba siempre en 0.
     */
    @Transactional
    public int marcarObligacionesVencidas() {
        return obligaciones.actualizarEstadoPorVencimiento(
                ObligacionPago.EstadoPago.PENDIENTE, ObligacionPago.EstadoPago.VENCIDO, LocalDate.now());
    }

    /**
     * ADMIN origina a mano la obligación del mes en curso de un estudiante para un rubro, sin
     * esperar a que la familia suba una transferencia primero (hallazgo FE-07 de la auditoría
     * funcional: un estudiante recién matriculado no tenía ninguna obligación que pagar, y
     * "Registrar pago" solo aparecía si ya existía una). Reutiliza el mismo mecanismo idempotente
     * que ya usa subirComprobante() — no duplica la obligación si ya existe.
     */
    @Transactional
    public FinanzasResponses.ObligacionResponse crearObligacion(Long idEstudiante, Integer idRubro) {
        ObligacionPago obligacion = obtenerOCrearObligacionDelMes(idEstudiante, idRubro);
        return toResponse(obligacion, pagos.findByObligacionIdOrderByFechaPagoDesc(obligacion.getId()));
    }

    static boolean admiteImporteInicial(ObligacionPago obligacion, boolean tienePagos) {
        return obligacion.getRubro().getTipo() == Rubro.TipoRubro.OTRO
                && obligacion.getRubro().getValor().signum() == 0
                && obligacion.getValor().signum() == 0 && !tienePagos;
    }

    /** Registro directo (efectivo/cheque/tarjeta) por un ADMIN — se da por aprobado en el acto. */
    @Transactional
    public FinanzasResponses.ObligacionResponse registrarPago(FinanzasRequests.PagoRequest req, Authentication auth) {
        Long idUsuario = usuarios.findByEmail(auth.getName()).orElseThrow().getId();
        ObligacionPago obligacion = obligaciones.bloquear(req.idObligacion())
                .orElseThrow(() -> new IllegalArgumentException("La obligación de pago no existe"));
        String metodo = req.metodo() != null && !req.metodo().isBlank() ? req.metodo() : "EFECTIVO";
        validarMonto(req.valorPagado());
        if ("TRANSFERENCIA".equals(metodo)) {
            throw new IllegalArgumentException("Las transferencias requieren comprobante o conciliación bancaria.");
        }
        if (req.claveIdempotencia() != null) {
            Pago existente = pagos.findByObligacionIdAndRegistradoPorAndClaveIdempotencia(
                    obligacion.getId(), idUsuario, req.claveIdempotencia()).orElse(null);
            if (existente != null) {
                if (existente.getValorPagado().compareTo(req.valorPagado()) != 0 || !existente.getMetodo().equals(metodo)) {
                    throw new IllegalArgumentException("La clave de operación ya se utilizó con otros datos.");
                }
                return toResponse(obligacion, pagos.findByObligacionIdOrderByFechaPagoDesc(obligacion.getId()));
            }
        }
        validarSaldo(obligacion, req.valorPagado());

        Pago pago = new Pago();
        pago.setObligacion(obligacion);
        pago.setValorPagado(req.valorPagado());
        pago.setMetodo(metodo);
        pago.setClaveIdempotencia(req.claveIdempotencia());
        pago.setNumeroRecibo(generarNumeroRecibo());
        pago.setRegistradoPor(idUsuario);
        pago.setEstadoRevision(Pago.EstadoRevision.APROBADO);
        pagos.saveAndFlush(pago);
        paymentEvents.transition(pago.getId(), null, "APROBADO", idUsuario);
        paymentEvents.notifyPayment(pago.getId(), obligacion.getId(), "CONFIRMADO");

        actualizarEstadoSiCorresponde(obligacion);
        return toResponse(obligacion, pagos.findByObligacionIdOrderByFechaPagoDesc(obligacion.getId()));
    }

    /**
     * El representante (o el propio estudiante) sube el comprobante de una transferencia. Queda
     * EN_REVISION: no marca la obligación como pagada todavía, eso lo decide un admin en aprobar().
     * <p>
     * Admite dos formas de indicar qué se está pagando:
     * <ul>
     *   <li>{@code idObligacion}: una obligación ya generada (por un admin, o por una subida anterior).</li>
     *   <li>{@code idRubro} + {@code idEstudiante}: el motivo de pago directamente — evita que un admin
     *       tenga que crear a mano la obligación de cada estudiante antes de que puedan pagar. Se
     *       busca (o se crea, con el valor del rubro) la obligación del mes en curso para ese
     *       estudiante y ese rubro.</li>
     * </ul>
     */
    @Transactional
    public FinanzasResponses.PagoRevisionResponse subirComprobante(Long idObligacion, Long idEstudiante, Integer idRubro,
            BigDecimal valorPagado, String banco, String asunto, String numeroReferencia, LocalDate fechaPago,
            MultipartFile archivo, Authentication auth) {

        ObligacionPago obligacion;
        if (idObligacion != null) {
            obligacion = obligaciones.bloquear(idObligacion)
                    .orElseThrow(() -> new NoSuchElementException("La obligación de pago no existe"));
            if (!estudianteService.esPropio(obligacion.getEstudiante().getId(), auth)) {
                throw new AccessDeniedException("No autorizado para pagar esta obligación");
            }
        } else if (idRubro != null && idEstudiante != null) {
            if (!estudianteService.esPropio(idEstudiante, auth)) {
                throw new AccessDeniedException("No autorizado para pagar a nombre de este estudiante");
            }
            ObligacionPago creada = obtenerOCrearObligacionDelMes(idEstudiante, idRubro);
            obligacion = obligaciones.bloquear(creada.getId()).orElseThrow();
        } else {
            throw new IllegalArgumentException("Debe indicar la obligación a pagar, o el motivo de pago y el estudiante.");
        }

        // Un rubro OTRO de tarifa cero permite declarar su importe inicial una sola vez.
        // Las obligaciones existentes y los OTRO con tarifa fija requieren ajuste administrativo.
        if (valorPagado != null) validarMonto(valorPagado);
        if (obligacion.getEstado() == ObligacionPago.EstadoPago.ANULADO || obligacion.getEstado() == ObligacionPago.EstadoPago.PAGADO) {
            throw new IllegalArgumentException("La obligación no admite nuevos comprobantes.");
        }
        if (valorPagado != null && valorPagado.compareTo(obligacion.getValor()) > 0) {
            if (!admiteImporteInicial(obligacion, pagos.existsByObligacionId(obligacion.getId()))) {
                throw new IllegalArgumentException("El monto de \"" + obligacion.getRubro().getNombre()
                        + "\" es fijo (" + obligacion.getValor() + ") — no puede pagar un monto mayor. "
                        + "Si el valor cambió, contacte a administración.");
            }
            obligacion.setValor(valorPagado);
            obligacion = obligaciones.save(obligacion);
        }

        if (fechaPago.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("La fecha de la transferencia no puede ser futura.");
        }
        BigDecimal monto = valorPagado != null ? valorPagado : saldo(obligacion);
        validarMonto(monto);
        validarSaldo(obligacion, monto);

        FileValidationService.Resultado r = validacion.validarComprobante(archivo, maxBytesComprobante);
        if (pagos.existsByObligacionIdAndComprobanteHash(obligacion.getId(), r.hashSha256())) {
            throw new IllegalArgumentException("Este comprobante ya fue subido antes para esta obligación.");
        }

        Long idUsuario = usuarios.findByEmail(auth.getName()).orElseThrow().getId();
        String clave = storage.generarClave("comprobantes/" + obligacion.getId(), archivo.getOriginalFilename());
        storage.subir(clave, r.contenido(), r.mimeType());
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        try { storage.eliminar(clave); } catch (RuntimeException ignored) {
                            // La limpieza operativa del storage revisa objetos no referenciados.
                        }
                    }
                }
            });
        }

        Pago pago = new Pago();
        pago.setObligacion(obligacion);
        pago.setValorPagado(monto);
        pago.setMetodo("TRANSFERENCIA");
        pago.setNumeroRecibo(generarNumeroRecibo());
        pago.setRegistradoPor(idUsuario);
        pago.setFechaPago(fechaPago.atStartOfDay().atOffset(OffsetDateTime.now().getOffset()));
        pago.setBancoOrigen(banco);
        pago.setAsunto(asunto);
        pago.setNumeroReferencia(numeroReferencia);
        pago.setComprobanteUrl(clave);
        pago.setComprobanteNombreOriginal(archivo.getOriginalFilename());
        pago.setComprobanteMimeType(r.mimeType());
        pago.setComprobanteTamanoBytes((long) r.contenido().length);
        pago.setComprobanteHash(r.hashSha256());
        pago.setEstadoRevision(Pago.EstadoRevision.EN_REVISION);
        pago = pagos.saveAndFlush(pago);
        paymentEvents.transition(pago.getId(), null, "EN_REVISION", idUsuario);
        paymentEvents.notifyPayment(pago.getId(), obligacion.getId(), "RECIBIDO");
        receiptAnalysis.encolar(pago.getId());

        return toRevisionResponse(pago);
    }

    /**
     * Encuentra la obligación del estudiante para ese rubro y el mes en curso; si no existe
     * todavía (nadie la había generado a mano), la crea con el valor vigente del rubro. Así el
     * admin no necesita dar de alta una obligación por cada estudiante antes de que puedan pagar.
     */
    private ObligacionPago obtenerOCrearObligacionDelMes(Long idEstudiante, Integer idRubro) {
        Estudiante estudiante = estudiantes.findById(idEstudiante)
                .orElseThrow(() -> new NoSuchElementException("El estudiante no existe"));
        if (!estudiante.isActivo()) throw new IllegalArgumentException("El estudiante no está activo.");
        Rubro vigente = rubros.findById(idRubro).orElseThrow(() -> new NoSuchElementException("El rubro no existe"));
        String anio = periodos.findFirstByActivoTrueOrderByFechaInicioDesc().map(p -> p.getAnioLectivo())
                .orElseThrow(() -> new IllegalArgumentException("No existe un período activo."));
        if (!vigente.getAnioLectivo().equals(anio)) throw new IllegalArgumentException("El rubro no corresponde al período activo.");
        LocalDate primerDiaMes = LocalDate.now().withDayOfMonth(1);
        pensionCharges.generateForStudent(idEstudiante, idRubro, primerDiaMes);
        return obligaciones.findByEstudianteIdAndRubroIdAndMes(idEstudiante, idRubro, primerDiaMes)
                .orElseGet(() -> {
                    Rubro rubro = rubros.findById(idRubro)
                            .orElseThrow(() -> new NoSuchElementException("El motivo de pago (rubro) no existe"));
                    obligaciones.crearSiNoExiste(
                            idEstudiante, idRubro, primerDiaMes, rubro.getValor(),
                            primerDiaMes.plusMonths(1).minusDays(1));
                    return obligaciones.findByEstudianteIdAndRubroIdAndMes(
                                    idEstudiante, idRubro, primerDiaMes)
                            .orElseThrow(() -> new IllegalStateException(
                                    "No se pudo recuperar la obligación creada de forma idempotente"));
                });
    }

    /** Cola de revisión del admin: transferencias con comprobante, esperando aprobación. Acotada
     * a 200 (ver INFORME_AUDITORIA_FUNCIONAL.md, BE-16) — misma cota que usa AuditoriaController. */
    @Transactional(readOnly = true)
    public List<FinanzasResponses.PagoRevisionResponse> colaRevision() {
        return pagos.findByEstadoRevisionOrderByFechaPagoAsc(Pago.EstadoRevision.EN_REVISION, PageRequest.of(0, 200)).stream()
                .map(this::toRevisionResponse)
                .toList();
    }

    @Transactional
    public FinanzasResponses.PagoRevisionResponse aprobar(Long idPago, String observaciones, Authentication auth) {
        Pago pago = revisarPrevio(idPago);
        if (pago.getEstadoRevision() == Pago.EstadoRevision.APROBADO) return toRevisionResponse(pago);
        if (pago.getEstadoRevision() != Pago.EstadoRevision.EN_REVISION) {
            throw new IllegalArgumentException("El pago ya tiene una decisión distinta.");
        }
        validarSaldo(pago.getObligacion(), pago.getValorPagado());
        Long idUsuario = usuarios.findByEmail(auth.getName()).orElseThrow().getId();
        pago.setEstadoRevision(Pago.EstadoRevision.APROBADO);
        pago.setObservacionesAdmin(observaciones);
        pago.setRevisadoPor(idUsuario);
        pago.setFechaRevision(OffsetDateTime.now());
        try {
            pago = pagos.saveAndFlush(pago);
        } catch (DataAccessException e) {
            // El trigger de Postgres rechaza con RAISE EXCEPTION (SQLSTATE genérico, no una
            // violación de constraint estándar) — sin este catch caía en el manejador
            // genérico de Exception y el admin recibía un 500 en vez de un mensaje de negocio.
            String causa = e.getMostSpecificCause().getMessage();
            throw new IllegalArgumentException(causa != null && causa.contains("suma de pagos")
                    ? "La suma de pagos aprobados superaría el valor de la obligación."
                    : "No se pudo aprobar el pago: la operación fue rechazada por una regla de integridad de datos.");
        }

        actualizarEstadoSiCorresponde(pago.getObligacion());
        paymentEvents.transition(pago.getId(), "EN_REVISION", "APROBADO", idUsuario);
        paymentEvents.notifyPayment(pago.getId(), pago.getObligacion().getId(), "CONFIRMADO");
        return toRevisionResponse(pago);
    }

    @Transactional
    public FinanzasResponses.PagoRevisionResponse rechazar(Long idPago, String observaciones, Authentication auth) {
        Pago pago = revisarPrevio(idPago);
        if (pago.getEstadoRevision() == Pago.EstadoRevision.RECHAZADO) return toRevisionResponse(pago);
        if (pago.getEstadoRevision() != Pago.EstadoRevision.EN_REVISION) {
            throw new IllegalArgumentException("El pago ya tiene una decisión distinta.");
        }
        Long idUsuario = usuarios.findByEmail(auth.getName()).orElseThrow().getId();
        pago.setEstadoRevision(Pago.EstadoRevision.RECHAZADO);
        pago.setObservacionesAdmin(observaciones);
        pago.setRevisadoPor(idUsuario);
        pago.setFechaRevision(OffsetDateTime.now());
        pago = pagos.saveAndFlush(pago);
        paymentEvents.transition(pago.getId(), "EN_REVISION", "RECHAZADO", idUsuario);
        paymentEvents.notifyPayment(pago.getId(), pago.getObligacion().getId(), "RECHAZADO");
        return toRevisionResponse(pago);
    }

    /** URL de descarga temporal del comprobante, verificando permisos primero. */
    @Transactional(readOnly = true)
    public String urlDescargaComprobante(Long idPago, Authentication auth) {
        Pago pago = pagos.findById(idPago).orElseThrow(() -> new NoSuchElementException("El pago no existe"));
        boolean esAdmin = auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"))
                || auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"));
        if (!esAdmin && !estudianteService.esPropio(pago.getObligacion().getEstudiante().getId(), auth)) {
            throw new AccessDeniedException("No autorizado para ver este comprobante");
        }
        if (pago.getComprobanteUrl() == null) {
            throw new NoSuchElementException("Este pago no tiene comprobante adjunto");
        }
        return storage.urlDescargaTemporal(pago.getComprobanteUrl());
    }

    private Pago revisarPrevio(Long idPago) {
        Long idObligacion = pagos.idObligacion(idPago).orElseThrow(() -> new NoSuchElementException("El pago no existe"));
        obligaciones.bloquear(idObligacion).orElseThrow();
        return pagos.bloquear(idPago).orElseThrow(() -> new NoSuchElementException("El pago no existe"));
    }

    private void validarMonto(BigDecimal monto) {
        if (monto == null || monto.signum() <= 0 || monto.compareTo(new BigDecimal("999999.99")) > 0 || monto.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("El monto debe ser positivo, con hasta dos decimales y máximo 999999.99.");
        }
    }

    private BigDecimal saldo(ObligacionPago obligacion) {
        return obligacion.getValor().subtract(pagos.findByObligacionIdOrderByFechaPagoDesc(obligacion.getId()).stream()
                .filter(p -> p.getEstadoRevision() == Pago.EstadoRevision.APROBADO)
                .map(Pago::getValorPagado).reduce(BigDecimal.ZERO, BigDecimal::add)).max(BigDecimal.ZERO);
    }

    private void validarSaldo(ObligacionPago obligacion, BigDecimal monto) {
        if (obligacion.getEstado() == ObligacionPago.EstadoPago.ANULADO || monto.compareTo(saldo(obligacion)) > 0) {
            throw new IllegalArgumentException("El monto supera el saldo pendiente o la obligación está anulada.");
        }
    }

    /** Contrato público de conciliación: el módulo bancario ya bloqueó y validó el movimiento. */
    @Transactional
    public Long confirmarMovimientoBancario(Long idMovimiento, Long idObligacion, Long idPago,
            BigDecimal monto, LocalDate fecha, String referencia, Authentication auth) {
        boolean admin = auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")
                || a.getAuthority().equals("ROLE_SUPER_ADMIN"));
        if (!admin) throw new AccessDeniedException("Operación financiera no autorizada.");
        Long actor = usuarios.findByEmail(auth.getName()).orElseThrow().getId();
        ObligacionPago obligacion = obligaciones.bloquear(idObligacion)
                .orElseThrow(() -> new NoSuchElementException("La obligación no existe."));
        validarMonto(monto);
        Pago pago;
        String anterior = null;
        if (idPago != null) {
            pago = pagos.bloquear(idPago).orElseThrow(() -> new NoSuchElementException("El pago no existe."));
            if (!pago.getObligacion().getId().equals(idObligacion) || pago.getValorPagado().compareTo(monto)!=0
                    || !"TRANSFERENCIA".equals(pago.getMetodo()) || pago.getEstadoRevision()==Pago.EstadoRevision.RECHAZADO
                    || (pago.getIdMovimientoBancario()!=null && !pago.getIdMovimientoBancario().equals(idMovimiento))) {
                throw new IllegalArgumentException("El pago no coincide con el movimiento o ya fue utilizado.");
            }
            anterior=pago.getEstadoRevision().name();
            if (pago.getEstadoRevision()!=Pago.EstadoRevision.APROBADO) validarSaldo(obligacion,monto);
        } else {
            validarSaldo(obligacion,monto);
            pago=new Pago();
            pago.setObligacion(obligacion);
            pago.setValorPagado(monto);
            pago.setMetodo("TRANSFERENCIA");
            pago.setNumeroRecibo(generarNumeroRecibo());
            pago.setRegistradoPor(actor);
            pago.setClaveIdempotencia("banco:"+idMovimiento);
            pago.setFechaPago(fecha.atStartOfDay(java.time.ZoneId.of("America/Guayaquil")).toOffsetDateTime());
            pago.setNumeroReferencia(referencia.length()>50 ? referencia.substring(0,50) : referencia);
        }
        pago.setIdMovimientoBancario(idMovimiento);
        pago.setEstadoRevision(Pago.EstadoRevision.APROBADO);
        pago.setRevisadoPor(actor);
        pago.setFechaRevision(OffsetDateTime.now());
        pago=pagos.saveAndFlush(pago);
        if (!"APROBADO".equals(anterior)) paymentEvents.transition(pago.getId(),anterior,"APROBADO",actor);
        actualizarEstadoSiCorresponde(obligacion);
        paymentEvents.notifyPayment(pago.getId(),idObligacion,"CONFIRMADO");
        return pago.getId();
    }

    /** Solo cuentan los pagos ya APROBADOS: uno EN_REVISION o RECHAZADO no marca la obligación como pagada. */
    private void actualizarEstadoSiCorresponde(ObligacionPago obligacion) {
        BigDecimal totalAprobado = pagos.findByObligacionIdOrderByFechaPagoDesc(obligacion.getId()).stream()
                .filter(p -> p.getEstadoRevision() == Pago.EstadoRevision.APROBADO)
                .map(Pago::getValorPagado)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (totalAprobado.compareTo(obligacion.getValor()) >= 0
                && obligacion.getEstado() != ObligacionPago.EstadoPago.PAGADO) {
            obligacion.setEstado(ObligacionPago.EstadoPago.PAGADO);
            obligaciones.save(obligacion);
        }
    }

    private FinanzasResponses.ObligacionResponse toResponse(ObligacionPago o, List<Pago> pagosDeLaObligacion) {
        Pago ultimoPago = pagosDeLaObligacion.stream().findFirst().orElse(null);
        FinanzasResponses.PagoResponse pagoResponse = ultimoPago == null ? null : new FinanzasResponses.PagoResponse(
                ultimoPago.getId(), ultimoPago.getValorPagado(), ultimoPago.getMetodo(),
                ultimoPago.getNumeroRecibo(), ultimoPago.getFechaPago(), ultimoPago.getEstadoRevision().name());
        return new FinanzasResponses.ObligacionResponse(
                o.getId(), o.getRubro().getNombre(), o.getRubro().getTipo().name(),
                o.getMes(), o.getValor(), o.getFechaVencimiento(), o.getEstado().name(),
                pagoResponse,
                pagosDeLaObligacion.stream().filter(p -> p.getEstadoRevision() == Pago.EstadoRevision.APROBADO)
                        .map(Pago::getValorPagado).reduce(BigDecimal.ZERO, BigDecimal::add),
                o.getValor().subtract(pagosDeLaObligacion.stream().filter(p -> p.getEstadoRevision() == Pago.EstadoRevision.APROBADO)
                        .map(Pago::getValorPagado).reduce(BigDecimal.ZERO, BigDecimal::add)).max(BigDecimal.ZERO),
                pagosDeLaObligacion.stream().filter(p -> p.getEstadoRevision() == Pago.EstadoRevision.EN_REVISION)
                        .map(Pago::getValorPagado).reduce(BigDecimal.ZERO, BigDecimal::add),
                pagosDeLaObligacion.stream().map(p -> new FinanzasResponses.PagoResponse(p.getId(), p.getValorPagado(),
                        p.getMetodo(), p.getNumeroRecibo(), p.getFechaPago(), p.getEstadoRevision().name())).toList());
    }

    private FinanzasResponses.PagoRevisionResponse toRevisionResponse(Pago p) {
        return new FinanzasResponses.PagoRevisionResponse(
                p.getId(), p.getObligacion().getId(), p.getObligacion().getEstudiante().nombreCompleto(),
                p.getObligacion().getRubro().getNombre(), p.getValorPagado(), p.getBancoOrigen(), p.getAsunto(),
                p.getNumeroReferencia(), p.getFechaPago(), p.getComprobanteNombreOriginal(),
                p.getEstadoRevision().name(), p.getObservacionesAdmin());
    }

    /** Drill-down "Estudiantes en mora" del Dashboard — un registro por estudiante con al menos
     * una obligación VENCIDO. Ver ObligacionPagoRepository.buscarEstudiantesEnMora(). */
    @Transactional(readOnly = true)
    public List<FinanzasResponses.EstudianteMoraResponse> listaMora() {
        return obligaciones.buscarEstudiantesEnMora().stream()
                .map(p -> new FinanzasResponses.EstudianteMoraResponse(
                        p.getIdEstudiante(), p.getCodigo(), p.getNombreCompleto(), p.getParalelo(),
                        p.getRepresentante(), p.getRepresentanteTelefono(), p.getRepresentanteEmail(),
                        p.getValorPendiente(), p.getFechaVencimientoMasAntigua(), p.getObligacionesVencidas()))
                .toList();
    }

    /**
     * Envía una comunicación sobre la mora de un estudiante por el canal indicado. RECORDATORIO y
     * NOTIFICACION comparten la misma implementación (notificación dentro de la app): la diferencia
     * entre ambos botones es solo el texto que el admin ve precargado en el frontend, no la lógica
     * de envío — evita duplicar la resolución de destinatarios en el backend.
     */
    @Transactional
    public void enviarComunicacionMora(Long idEstudiante, FinanzasRequests.ComunicacionMoraRequest req, Authentication auth) {
        Estudiante estudiante = estudiantes.findById(idEstudiante)
                .orElseThrow(() -> new NoSuchElementException("El estudiante no existe"));
        String asunto = (req.asunto() == null || req.asunto().isBlank()) ? "Pago pendiente" : req.asunto();

        switch (req.canal()) {
            case RECORDATORIO, NOTIFICACION -> {
                if (estudiante.getUsuario() != null) {
                    notificacionService.crearGenerica(estudiante.getUsuario().getId(),
                            Notificacion.TipoNotificacion.PAGO, req.mensaje());
                }
                Usuario cuentaRepresentante = usuarioRepresentante(estudiante);
                if (cuentaRepresentante != null) {
                    notificacionService.crearGenerica(cuentaRepresentante.getId(),
                            Notificacion.TipoNotificacion.PAGO, req.mensaje());
                }
            }
            case MENSAJE_INTERNO -> {
                List<Long> destinatarios = new ArrayList<>();
                if (estudiante.getUsuario() != null) destinatarios.add(estudiante.getUsuario().getId());
                Usuario cuentaRepresentante = usuarioRepresentante(estudiante);
                if (cuentaRepresentante != null) destinatarios.add(cuentaRepresentante.getId());
                if (destinatarios.isEmpty()) {
                    throw new IllegalArgumentException("Este estudiante no tiene representante ni cuenta propia a la cual enviar el mensaje.");
                }
                mensajeService.enviar(new MensajeRequests.EnviarMensajeRequest(destinatarios, asunto, req.mensaje()), auth);
            }
            case EMAIL -> {
                String email = emailRepresentante(estudiante);
                if (email == null || email.isBlank()) {
                    throw new IllegalArgumentException("Este estudiante no tiene representante registrado con correo electrónico.");
                }
                emailService.enviar(email, asunto, req.mensaje());
            }
        }
    }

    /** Drill-down administrativo de todos los saldos reales pendientes, no solo los vencidos. */
    @Transactional(readOnly = true)
    public List<FinanzasResponses.ValorPendienteResponse> valoresPendientes() {
        return obligaciones.buscarValoresPendientes().stream()
                .map(p -> new FinanzasResponses.ValorPendienteResponse(
                        p.getIdEstudiante(), p.getCodigo(), p.getNombreCompleto(), p.getCurso(), p.getParalelo(),
                        p.getRepresentante(), p.getRepresentanteEmail(), p.getRepresentanteTelefono(),
                        p.getValorTotalPendiente(), p.getCantidadObligaciones(), p.getObligacionesVencidas(),
                        p.getFechaVencimientoMasAntigua()))
                .toList();
    }

    @Transactional
    public void notificarValoresPendientes(Long idEstudiante, String mensaje) {
        Estudiante estudiante = estudiantes.findById(idEstudiante)
                .orElseThrow(() -> new NoSuchElementException("El estudiante no existe"));
        if (!estudiante.isActivo()) {
            throw new IllegalArgumentException("El estudiante ya no está activo");
        }
        if (!obligaciones.tieneValoresPendientes(idEstudiante)) {
            throw new IllegalArgumentException("El estudiante ya no tiene valores pendientes");
        }
        Set<Long> destinatarios = new LinkedHashSet<>();
        if (estudiante.getUsuario() != null) destinatarios.add(estudiante.getUsuario().getId());
        if (estudiante.getRepresentante() != null && estudiante.getRepresentante().getUsuario() != null) {
            destinatarios.add(estudiante.getRepresentante().getUsuario().getId());
        }
        destinatarios.forEach(id -> notificacionService.crearGenerica(
                id, Notificacion.TipoNotificacion.PAGO, mensaje.trim()));
    }

    private String generarNumeroRecibo() {
        StringBuilder sb = new StringBuilder("REC-");
        for (int i = 0; i < 10; i++) sb.append(random.nextInt(10));
        return sb.toString();
    }

    private Usuario usuarioRepresentante(Estudiante estudiante) {
        return estudiante.getRepresentante() != null
                ? estudiante.getRepresentante().getUsuario()
                : null;
    }

    private String emailRepresentante(Estudiante estudiante) {
        if (estudiante.getRepresentanteEmail() != null && !estudiante.getRepresentanteEmail().isBlank()) {
            return estudiante.getRepresentanteEmail().trim();
        }
        Usuario cuentaRepresentante = usuarioRepresentante(estudiante);
        return cuentaRepresentante != null ? cuentaRepresentante.getEmail() : null;
    }
}
