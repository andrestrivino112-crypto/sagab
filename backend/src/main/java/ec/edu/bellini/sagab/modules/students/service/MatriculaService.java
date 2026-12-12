package ec.edu.bellini.sagab.modules.students.service;

import ec.edu.bellini.sagab.modules.students.dto.request.MatriculaRequests;
import ec.edu.bellini.sagab.modules.students.dto.response.MatriculaResponses;

import ec.edu.bellini.sagab.modules.identity.service.TokenCredencialService;

import ec.edu.bellini.sagab.shared.utils.CedulaEcuatoriana;
import ec.edu.bellini.sagab.shared.utils.UsernameGenerator;

import ec.edu.bellini.sagab.modules.students.entity.Estudiante;
import ec.edu.bellini.sagab.modules.students.entity.OrigenMatricula;
import ec.edu.bellini.sagab.shared.exception.DuplicadoException;
import ec.edu.bellini.sagab.shared.exception.ReglaNegocioException;
import ec.edu.bellini.sagab.modules.academic.entity.Paralelo;
import ec.edu.bellini.sagab.modules.identity.entity.Rol;
import ec.edu.bellini.sagab.modules.identity.entity.Usuario;
import ec.edu.bellini.sagab.modules.students.repository.EstudianteRepository;
import ec.edu.bellini.sagab.modules.activities.repository.EntregaTareaRepository;
import ec.edu.bellini.sagab.modules.academic.repository.ParaleloRepository;
import ec.edu.bellini.sagab.modules.identity.repository.RolRepository;
import ec.edu.bellini.sagab.modules.identity.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.time.OffsetDateTime;

/**
 * Alta de matrícula (RF de admisión): crea al estudiante y su cuenta de acceso
 * (rol ESTUDIANTE, activación enviada al correo del representante). Los datos del
 * padre, madre o representante se conservan exclusivamente como información de
 * la ficha de matrícula: este flujo nunca crea una cuenta familiar.
 */
@Service
public class MatriculaService implements AltaMatriculas {

    private static final List<String> DOCUMENTOS_REQUERIDOS =
            List.of("cedula_est", "partida", "foto", "conducta");
    private final EstudianteRepository estudiantes;
    private final UsuarioRepository usuarios;
    private final RolRepository roles;
    private final ParaleloRepository paralelos;
    private final EntregaTareaRepository entregas;
    private final TokenCredencialService credenciales;
    private final String dominioEstudiantes;
    private final String modoEntregaCredencial;
    private final String webPublica;

    public MatriculaService(EstudianteRepository estudiantes,
                            UsuarioRepository usuarios, RolRepository roles, ParaleloRepository paralelos,
                            EntregaTareaRepository entregas, TokenCredencialService credenciales,
                            @Value("${sagab.institucion.dominio-estudiantes}")
                            String dominioEstudiantes,
                            @Value("${sagab.invitaciones.modo-envio:EMAIL}") String modoEntregaCredencial,
                            @Value("${sagab.public-url:${SAGAB_PUBLIC_URL:http://localhost:8088}}")
                            String webPublica) {
        this.estudiantes = estudiantes;
        this.usuarios = usuarios;
        this.roles = roles;
        this.paralelos = paralelos;
        this.entregas = entregas;
        this.credenciales = credenciales;
        this.dominioEstudiantes = normalizarDominio(dominioEstudiantes);
        this.modoEntregaCredencial = normalizarModoEntrega(modoEntregaCredencial);
        this.webPublica = quitarBarraFinal(webPublica);
    }

    @Override
    @Transactional
    public MatriculaResponses.MatriculaResponse crear(MatriculaRequests.MatriculaRequest req,
                                                      OrigenMatricula origen) {
        Set<String> documentosEntregados = req.documentos() == null
                ? Set.of()
                : new HashSet<>(req.documentos());
        if (req.documentos() == null
                || req.documentos().size() != DOCUMENTOS_REQUERIDOS.size()
                || !documentosEntregados.equals(new HashSet<>(DOCUMENTOS_REQUERIDOS))) {
            throw new ReglaNegocioException("documentos",
                    "No se puede matricular al estudiante sin todos los documentos requeridos");
        }
        if (!CedulaEcuatoriana.esValida(req.estudianteCedula())) {
            throw new ReglaNegocioException("estudianteCedula", "Cédula del estudiante inválida");
        }
        if (!CedulaEcuatoriana.esValida(req.representanteCedula())) {
            throw new ReglaNegocioException("representanteCedula", "Cédula del representante inválida");
        }
        if (req.estudianteCedula().equals(req.representanteCedula())) {
            throw new ReglaNegocioException("representanteCedula",
                    "La cédula del estudiante y la del representante no pueden ser iguales");
        }
        if (estudiantes.existsByCedula(req.estudianteCedula())) {
            throw new DuplicadoException("estudianteCedula", "Ya existe un estudiante matriculado con esa cédula");
        }
        if (usuarios.existsByCedula(req.estudianteCedula())) {
            throw new DuplicadoException("estudianteCedula", "Ya existe un usuario con la cédula del estudiante");
        }

        if (!ReglasMatricula.edadPermitida(req.fechaNacimiento())) {
            throw new ReglaNegocioException("fechaNacimiento", ReglasMatricula.MENSAJE_EDAD);
        }

        String tipoSangre = normalizarTipoSangre(req.tipoSangre());

        Paralelo paralelo = paralelos.findByNivelAndSeccionAndAnioLectivo(req.nivel(), req.seccion(), req.anioLectivo())
                .orElseThrow(() -> new IllegalArgumentException("El paralelo seleccionado no existe"));

        Rol rolEstudiante = roles.findByCodigo("ESTUDIANTE")
                .orElseThrow(() -> new IllegalStateException("Falta el rol ESTUDIANTE en la base de datos"));

        // Cuenta de acceso del estudiante: pendiente hasta que su representante use el enlace.
        String usernameEstudiante = UsernameGenerator.generar(
                req.estudianteNombres(), req.estudianteApellidos(),
                u -> usuarios.findByUsername(u).isPresent()
                        || usuarios.existsByEmail(u + "@" + dominioEstudiantes));

        Usuario usuarioEst = new Usuario();
        usuarioEst.setUsername(usernameEstudiante);
        usuarioEst.setEmail(usernameEstudiante + "@" + dominioEstudiantes);
        usuarioEst.setNombres(req.estudianteNombres().trim());
        usuarioEst.setApellidos(req.estudianteApellidos().trim());
        usuarioEst.setCedula(req.estudianteCedula());
        usuarioEst.setTelefono(req.telefonoEstudiante());
        usuarioEst.setHashPassword(credenciales.generarHashNoUtilizable());
        usuarioEst.setDebeCambiarClave(true);
        usuarioEst.setEstado(Usuario.EstadoUsuario.INACTIVO);
        Set<Rol> rolesEstudiante = new HashSet<>();
        rolesEstudiante.add(rolEstudiante);
        usuarioEst.setRoles(rolesEstudiante);
        usuarioEst = usuarios.saveAndFlush(usuarioEst);

        String codigo = "EST-" + String.format("%04d", estudiantes.siguienteCodigoSecuencial());

        Estudiante est = new Estudiante();
        est.setCodigo(codigo);
        est.setOrigen(origen);
        est.setCedula(req.estudianteCedula());
        est.setNombres(req.estudianteNombres().trim());
        est.setApellidos(req.estudianteApellidos().trim());
        est.setFechaNacimiento(req.fechaNacimiento());
        est.setGenero(req.genero());
        est.setParalelo(paralelo);
        // El representante queda como parte de la ficha; no se crea Usuario ni Representante.
        est.setRepresentante(null);
        est.setUsuario(usuarioEst);
        est.setTelefono(vacioANulo(req.telefonoEstudiante()));
        est.setTipoSangre(tipoSangre);
        est.setCondicionMedica(req.condicionMedica());
        est.setInstitucionProcedencia(req.institucionProcedencia());
        est.setContactoEmergencia(req.contactoEmergencia());
        est.setRepresentanteNombres(req.representanteNombres().trim());
        est.setRepresentanteApellidos(req.representanteApellidos().trim());
        est.setRepresentanteCedula(req.representanteCedula());
        est.setParentesco(req.parentesco().trim());
        est.setRepresentanteEmail(req.representanteEmail().toLowerCase().trim());
        est.setRepresentanteTelefono(req.representanteTelefono());
        est.setDireccion(req.direccion().trim());
        est.setDocumentosEntregados(String.join(",", DOCUMENTOS_REQUERIDOS));
        est.setActivo(true);
        // El IDENTITY insert se fuerza antes del INSERT nativo de entregas para que la FK del
        // estudiante exista. El ON CONFLICT del repositorio hace seguro cualquier reintento.
        est = estudiantes.saveAndFlush(est);
        entregas.crearPendientesParaTareasAbiertas(est.getId(), paralelo.getId(), OffsetDateTime.now());
        TokenCredencialService.CredencialEmitida emitida =
                credenciales.emitirActivacionMatricula(usuarioEst, est.getRepresentanteEmail(),
                        est.getCodigo(), null);

        return new MatriculaResponses.MatriculaResponse(
                est.getId(), est.getCodigo(), usernameEstudiante, modoEntregaCredencial,
                enlaceAdministrativo(emitida));
    }

    private static String vacioANulo(String valor) {
        return valor == null || valor.isBlank() ? null : valor.strip();
    }

    private String normalizarTipoSangre(String valor) {
        if (valor == null || valor.isBlank()) return null;
        String limpio = valor.trim().toUpperCase();
        if (!List.of("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-").contains(limpio)) {
            throw new IllegalArgumentException("El tipo de sangre debe ser un tipo real o quedar vacío");
        }
        return limpio;
    }

    private String normalizarDominio(String valor) {
        if (valor == null) throw new IllegalArgumentException("Falta el dominio de estudiantes");
        String limpio = valor.trim().toLowerCase(java.util.Locale.ROOT);
        if (limpio.startsWith("@")) limpio = limpio.substring(1);
        if (limpio.length() > 253 || !limpio.matches(
                "(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}")) {
            throw new IllegalArgumentException("El dominio de estudiantes no es válido");
        }
        return limpio;
    }

    private String normalizarModoEntrega(String valor) {
        String modo = valor == null ? "" : valor.trim().toUpperCase(java.util.Locale.ROOT);
        if (!"EMAIL".equals(modo) && !"ADMIN_LINK".equals(modo) && !"BOTH".equals(modo)) {
            throw new IllegalArgumentException("El modo de entrega debe ser EMAIL, ADMIN_LINK o BOTH");
        }
        return modo;
    }

    private String enlaceAdministrativo(TokenCredencialService.CredencialEmitida emitida) {
        if ("EMAIL".equals(modoEntregaCredencial) || emitida == null) return null;
        return webPublica + "/#/activar-cuenta?token=" + emitida.token();
    }

    private String quitarBarraFinal(String valor) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException("Falta la URL pública de SAGAB");
        }
        String limpia = valor.trim();
        return limpia.endsWith("/") ? limpia.substring(0, limpia.length() - 1) : limpia;
    }
}
