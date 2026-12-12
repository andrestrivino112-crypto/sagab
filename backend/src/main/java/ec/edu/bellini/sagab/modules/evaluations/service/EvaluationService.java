package ec.edu.bellini.sagab.modules.evaluations.service;

import ec.edu.bellini.sagab.modules.evaluations.dto.request.ConsultaEvaluacionesRequest;
import ec.edu.bellini.sagab.shared.dto.response.PaginaResponse;
import ec.edu.bellini.sagab.modules.evaluations.mapper.EvaluationQuestionMapper;
import ec.edu.bellini.sagab.modules.evaluations.dto.response.HojaEvaluacionResponse;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.bellini.sagab.modules.activities.entity.EntregaTarea;
import ec.edu.bellini.sagab.modules.students.entity.Estudiante;
import ec.edu.bellini.sagab.modules.evaluations.dto.EvaluationDtos.*;
import ec.edu.bellini.sagab.modules.evaluations.dto.request.EvaluationRequests.*;
import ec.edu.bellini.sagab.modules.evaluations.dto.response.EvaluationResponses.*;
import ec.edu.bellini.sagab.modules.evaluations.entity.*;
import ec.edu.bellini.sagab.modules.evaluations.integration.EvaluationAcademicBridge;
import ec.edu.bellini.sagab.modules.evaluations.repository.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.PageRequest;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class EvaluationService {
    private final EvaluationRepository evaluaciones;
    private final EvaluationAccess acceso;
    private final EvaluationAttemptRepository intentos;
    private final EvaluationEnrollmentRepository participantes;
    private final EvaluationFileRepository archivos;
    private final EvaluationLocks locks;
    private final EvaluationAcademicBridge academico;
    private final EvaluationGrading corrector;
    private final ObjectMapper json;
    private final Clock reloj;
    @Autowired
    public EvaluationService(EvaluationRepository evaluaciones,EvaluationAttemptRepository intentos,
            EvaluationEnrollmentRepository participantes,EvaluationFileRepository archivos,EvaluationLocks locks,
            EvaluationAcademicBridge academico,EvaluationGrading corrector,ObjectMapper json, EvaluationAccess acceso) {
        this(evaluaciones,intentos,participantes,archivos,locks,academico,corrector,json,acceso,Clock.systemUTC());
    }
    EvaluationService(EvaluationRepository evaluaciones,EvaluationAttemptRepository intentos,
            EvaluationEnrollmentRepository participantes,EvaluationFileRepository archivos,EvaluationLocks locks,
            EvaluationAcademicBridge academico,EvaluationGrading corrector,ObjectMapper json,EvaluationAccess acceso,Clock reloj) {
        this.acceso=acceso;this.evaluaciones=evaluaciones;this.intentos=intentos;this.participantes=participantes;
        this.archivos=archivos;this.locks=locks;this.academico=academico;this.corrector=corrector;this.json=json;this.reloj=reloj;
    }
    OffsetDateTime ahora() { return OffsetDateTime.now(reloj); }
    List<Pregunta> preguntas(Evaluation e) { return json.convertValue(e.getPreguntas(),new TypeReference<>(){}); }
    Map<String,List<String>> respuestas(EvaluationAttempt i) { return json.convertValue(i.getRespuestas(),new TypeReference<>(){}); }
    Map<String,BigDecimal> puntos(EvaluationAttempt i) { return json.convertValue(i.getPuntos(),new TypeReference<>(){}); }
    List<String> pendientes(EvaluationAttempt i) { return json.convertValue(i.getPendientes(),new TypeReference<>(){}); }
    private Evaluation buscar(Long id) { return evaluaciones.findById(id).orElseThrow(()->new NoSuchElementException("La evaluación no está disponible")); }
    @Transactional
    public Evaluacion crear(Guardar req,Authentication auth) {
        Evaluation e=new Evaluation();e.setAsignacion(academico.asignacion(req.idAsignacion(),auth));
        academico.exigirGestion(e.getAsignacion(),auth);e.setCreadoPor(academico.actor(auth));e.setCreadoEn(ahora());
        aplicar(e,req);return autor(evaluaciones.saveAndFlush(e));
    }
    @Transactional
    public Evaluacion guardar(Long id,Guardar req,Authentication auth) {
        Evaluation e=acceso.paraGestion(id,auth,true);exigirBorrador(e);
        if(e.getRevision()!=req.revision()) throw new EvaluationConflictException("El borrador cambió; recargue antes de guardar");
        if(!e.getAsignacion().getId().equals(req.idAsignacion())) throw new IllegalArgumentException("La asignación del borrador no se puede cambiar");
        aplicar(e,req);return autor(evaluaciones.saveAndFlush(e));
    }
    private void aplicar(Evaluation e,Guardar r) {
        if(!r.cierre().isAfter(r.apertura())) throw new IllegalArgumentException("El cierre debe ser posterior a la apertura");
        corrector.validar(r.preguntas(),false);
        e.setTitulo(r.titulo().trim());e.setDescripcion(r.descripcion());e.setInstrucciones(r.instrucciones());
        e.setParcial(r.parcial());e.setApertura(r.apertura());e.setCierre(r.cierre());
        e.setDuracionMinutos(r.duracionMinutos());e.setIntentosMaximos(r.intentosMaximos());
        e.setMezclarPreguntas(r.mezclarPreguntas());e.setMezclarOpciones(r.mezclarOpciones());
        e.setMostrarCorrectas(r.mostrarCorrectas());e.setPublicacionResultados(r.publicacionResultados());
        e.setPreguntas(json.valueToTree(r.preguntas()));
    }
    private void exigirBorrador(Evaluation e) {
        if(!e.getEstado().equals("BORRADOR")) throw new IllegalArgumentException("Una evaluación publicada es inmutable; duplíquela para cambiarla");
    }
    @Transactional(readOnly=true)
    public Evaluacion obtener(Long id,Authentication auth) { return autor(acceso.paraGestion(id,auth,false)); }
    @Transactional(readOnly = true)
    public HojaEvaluacionResponse hoja(long id, Authentication auth) {
        Evaluation e = acceso.paraGestion(id, auth, false);
        var preguntas = preguntas(e);
        var asignacion = e.getAsignacion();
        return new HojaEvaluacionResponse(e.getTitulo(), asignacion.getMateria().getNombre(),
                asignacion.getParalelo().etiqueta(), e.getInstrucciones(), e.getDuracionMinutos(),
                corrector.total(preguntas), EvaluationQuestionMapper.paraResolver(preguntas, id,
                        e.isMezclarPreguntas(), e.isMezclarOpciones()));
    }

    @Transactional(readOnly=true)
    public List<Evaluacion> porAsignacion(Long id,Authentication auth) {
        academico.exigirGestion(academico.asignacion(id,auth),auth);
        return evaluaciones.findByAsignacionIdOrderByCreadoEnDesc(id).stream().map(this::autor).toList();
    }
    @Transactional(readOnly = true)
    public PaginaResponse<Evaluacion> buscar(long id, ConsultaEvaluacionesRequest consulta, Authentication auth) {
        academico.exigirGestion(academico.asignacion(id, auth), auth);
        var pagina = evaluaciones.buscar(id, consulta.q(), consulta.estado(),
                PageRequest.of(consulta.pagina(), consulta.tamano())).map(this::autor);
        return PaginaResponse.de(pagina.getContent(), pagina.getNumber(), pagina.getSize(), pagina.getTotalElements());
    }

    @Transactional
    public Evaluacion duplicar(Long id,Authentication auth) {
        Evaluation original=acceso.paraGestion(id,auth,false);Evaluation e=new Evaluation();
        e.setAsignacion(original.getAsignacion());e.setCreadoPor(academico.actor(auth));e.setCreadoEn(ahora());
        aplicar(e,new Guardar(original.getAsignacion().getId(),("Copia de "+original.getTitulo()).substring(0,Math.min(150,9+original.getTitulo().length())),
            original.getDescripcion(),original.getInstrucciones(),original.getParcial(),ahora().plusDays(1),ahora().plusDays(8),
            original.getDuracionMinutos(),original.getIntentosMaximos(),original.isMezclarPreguntas(),original.isMezclarOpciones(),
            original.isMostrarCorrectas(),original.getPublicacionResultados(),preguntas(original),0));
        // Los archivos de otra evaluación no se heredan por referencia: requieren subida propia.
        List<Pregunta> sinImagen=preguntas(e).stream().map(p->new Pregunta(p.id(),p.tipo(),p.enunciado(),p.seccion(),p.puntos(),
            p.obligatoria(),p.formula(),null,p.opciones(),p.columnaDerecha(),p.correctas(),p.sensibleMayusculas())).toList();
        e.setPreguntas(json.valueToTree(sinImagen));return autor(evaluaciones.saveAndFlush(e));
    }
    @Transactional
    public Evaluacion publicar(Long id,Authentication auth) {
        Evaluation e=acceso.paraGestion(id,auth,true);
        if(e.getEstado().equals("PUBLICADA")) return autor(e);
        exigirBorrador(e);
        if(!e.getCierre().isAfter(ahora())) throw new IllegalArgumentException("El cierre debe estar en el futuro");
        if(!e.getAsignacion().getPeriodo().isActivo()) throw new IllegalArgumentException("El período académico no está activo");
        List<Pregunta> ps=preguntas(e);corrector.validar(ps,true);
        for(Pregunta p:ps) if(p.idImagen()!=null) {
            EvaluationFile f=archivos.findById(p.idImagen()).orElseThrow(()->new IllegalArgumentException("La imagen no existe"));
            if(!f.getEvaluacion().getId().equals(id) || f.getIntento()!=null || !f.getMime().startsWith("image/"))
                throw new IllegalArgumentException("La imagen no pertenece al borrador");
        }
        e.setTarea(academico.crearActividad(e.getAsignacion(),e.getTitulo(),e.getDescripcion(),e.getCierre(),
            e.getParcial(),corrector.total(ps),e.getCreadoPor()));
        e.setEstado("PUBLICADA");evaluaciones.saveAndFlush(e);
        for(EntregaTarea entrega:academico.entregas(e.getTarea().getId())) altaParticipante(e,entrega);
        return autor(e);
    }
    private EvaluationEnrollment altaParticipante(Evaluation e,EntregaTarea entrega) {
        return participantes.findById(entrega.getId()).orElseGet(()->{
            EvaluationEnrollment p=new EvaluationEnrollment();p.setEntrega(entrega);p.setEvaluacion(e);
            return participantes.saveAndFlush(p);
        });
    }
    private Evaluacion autor(Evaluation e) {
        List<Pregunta> ps=preguntas(e);
        return new Evaluacion(e.getId(),e.getAsignacion().getId(),e.getTarea()==null?null:e.getTarea().getId(),
            e.getTitulo(),e.getDescripcion(),e.getInstrucciones(),e.getParcial(),e.getApertura(),e.getCierre(),
            e.getDuracionMinutos(),e.getIntentosMaximos(),e.isMezclarPreguntas(),e.isMezclarOpciones(),e.isMostrarCorrectas(),
            e.getPublicacionResultados(),e.getEstado(),corrector.total(ps),ps,e.getRevision());
    }
    private void exigirMatricula(Evaluation e,Estudiante alumno) {
        if(!e.getEstado().equals("PUBLICADA") || alumno.getParalelo()==null
                || !alumno.getParalelo().getId().equals(e.getAsignacion().getParalelo().getId()))
            throw new AccessDeniedException("La evaluación no está asignada al estudiante");
    }
    @Transactional(readOnly=true)
    public List<Resumen> paraEstudiante(Long id,Authentication auth) {
        Estudiante est=academico.familiar(id,auth);
        if(est.getParalelo()==null) return List.of();
        return evaluaciones.paraParalelo(est.getParalelo().getId()).stream().map(e->{
            // Las consultas de participación y evidencia se acotan por evaluación y matrícula.
            EvaluationEnrollment p=participantes.findByEvaluacionId(e.getId()).stream()
                .filter(x->x.getEntrega().getEstudiante().getId().equals(id)).findFirst().orElse(null);
            List<EvaluationAttempt> is=p==null?List.of():intentos.findByEntregaIdOrderByNumeroAsc(p.getId());
            Long activo=is.stream().filter(i->i.getEstado().equals("EN_CURSO")).map(EvaluationAttempt::getId).findFirst().orElse(null);
            String estado=p==null?"PENDIENTE":p.getEntrega().getNota()!=null?"CALIFICADA":is.stream().anyMatch(i->i.getEstado().equals("PENDIENTE_REVISION"))
                ?"PENDIENTE_REVISION":p.getFinalizadoEn()!=null?"RESULTADO_PENDIENTE":"PENDIENTE";
            return new Resumen(e.getId(),e.getTarea().getId(),e.getTitulo(),e.getAsignacion().getMateria().getNombre(),
                e.getAsignacion().getParalelo().etiqueta(),e.getParcial(),e.getEstado(),e.getApertura(),e.getCierre(),
                e.getDuracionMinutos(),e.getIntentosMaximos(),is.size(),activo,p!=null&&p.getFinalizadoEn()!=null,
                p==null?null:p.getEntrega().getNota(),estado,is.isEmpty()?null:is.get(is.size()-1).getId());
        }).toList();
    }
    @Transactional
    public Intento iniciar(Long id,Iniciar req,Authentication auth) {
        Evaluation e=buscar(id);Estudiante alumno=academico.alumno(auth);exigirMatricula(e,alumno);
        EntregaTarea entrega=academico.entrega(e.getTarea().getId(),alumno.getId());
        EvaluationEnrollment p=altaParticipante(e,entrega);
        List<EvaluationAttempt> previos=intentos.findByEntregaIdOrderByNumeroAsc(entrega.getId());
        Optional<EvaluationAttempt> mismo=previos.stream().filter(i->i.getSolicitud().equals(req.solicitud())).findFirst();
        if(mismo.isPresent()) { cerrarSiVencido(mismo.get(),p); return alumno(mismo.get(),p,false); }
        Optional<EvaluationAttempt> activo=previos.stream().filter(i->i.getEstado().equals("EN_CURSO")).findFirst();
        if(activo.isPresent()) {
            cerrarSiVencido(activo.get(),p);
            return alumno(activo.get(),p,false);
        }
        if(p.getFinalizadoEn()!=null || entrega.getNota()!=null || previos.size()>=e.getIntentosMaximos())
            throw new IllegalArgumentException("La evaluación ya está finalizada o no quedan intentos");
        OffsetDateTime now=ahora();
        if(now.isBefore(e.getApertura()) || !now.isBefore(e.getCierre()))
            throw new IllegalArgumentException("La evaluación no está abierta");
        EvaluationAttempt i=new EvaluationAttempt();i.setEvaluacion(e);i.setEntrega(entrega);
        i.setNumero(previos.size()+1);i.setSolicitud(req.solicitud());i.setIniciadoEn(now);
        OffsetDateTime duracion=now.plusMinutes(e.getDuracionMinutos());i.setVenceEn(duracion.isBefore(e.getCierre())?duracion:e.getCierre());
        i.setRespuestas(json.createObjectNode());i.setPuntos(json.createObjectNode());i.setPendientes(json.createArrayNode());
        return alumno(intentos.saveAndFlush(i),p,false);
    }
    private EvaluationAttempt propio(Long id,Authentication auth) {
        EvaluationAttempt i=intentos.findById(id).orElseThrow(()->new NoSuchElementException("El intento no está disponible"));
        Estudiante est=academico.alumno(auth);
        if(!i.getEntrega().getEstudiante().getId().equals(est.getId())) throw new AccessDeniedException("No autorizado");
        exigirMatricula(i.getEvaluacion(),est);return i;
    }
    private EvaluationEnrollment bloquearParticipante(EvaluationAttempt i) {
        academico.bloquearEntrega(i.getEntrega().getId());
        return participantes.findById(i.getEntrega().getId()).orElseThrow();
    }
    @Transactional
    public Intento recuperar(Long id,Authentication auth) {
        EvaluationAttempt i=propio(id,auth);EvaluationEnrollment p=bloquearParticipante(i);
        i=locks.bloquearIntento(id);cerrarSiVencido(i,p);return alumno(i,p,false);
    }
    @Transactional
    public Intento guardarRespuestas(Long id,Respuestas req,Authentication auth) {
        EvaluationAttempt i=propio(id,auth);EvaluationEnrollment p=bloquearParticipante(i);
        i=locks.bloquearIntento(id);
        if(!i.getEstado().equals("EN_CURSO")) throw new EvaluationConflictException("El intento ya fue entregado");
        if(!ahora().isBefore(i.getVenceEn())) {
            // No se aplica el cuerpo tardío. La entrega persistida será finalizada por el job o al recuperar.
            throw new EvaluationConflictException("Se agotó el tiempo; las nuevas respuestas no fueron aceptadas");
        }
        if(req.revision()!=i.getRevision()) throw new EvaluationConflictException("Hay otra versión de respuestas; recupere el intento");
        validarRespuestas(i,req.respuestas());i.setRespuestas(json.valueToTree(req.respuestas()));
        return alumno(intentos.saveAndFlush(i),p,false);
    }
    private void validarRespuestas(EvaluationAttempt intento,Map<String,List<String>> rs) {
        Map<String,Pregunta> ps=preguntas(intento.getEvaluacion()).stream().collect(Collectors.toMap(Pregunta::id,p->p));
        for(var entry:rs.entrySet()) {
            Pregunta p=ps.get(entry.getKey());List<String> r=entry.getValue();
            if(p==null || r==null || r.size()>30 || r.stream().anyMatch(s->s==null||s.length()>5000))
                throw new IllegalArgumentException("Las respuestas contienen un formato inválido");
            if(new HashSet<>(r).size()!=r.size() && p.tipo()!=Tipo.COMPLETAR)
                throw new IllegalArgumentException("La respuesta contiene elementos duplicados");
            Set<String> opciones=p.opciones().stream().map(Opcion::id).collect(Collectors.toSet());
            if(List.of(Tipo.OPCION_UNICA,Tipo.SELECCION_MULTIPLE,Tipo.VERDADERO_FALSO,Tipo.IMAGEN,Tipo.ORDENAR).contains(p.tipo())
                && !opciones.containsAll(r)) throw new IllegalArgumentException("La respuesta contiene una opción inválida");
            if(List.of(Tipo.OPCION_UNICA,Tipo.VERDADERO_FALSO,Tipo.IMAGEN,Tipo.RESPUESTA_CORTA,Tipo.RESPUESTA_LARGA,Tipo.FORMULA,Tipo.ARCHIVO).contains(p.tipo()) && r.size()>1)
                throw new IllegalArgumentException("La pregunta admite una sola respuesta");
            if(p.tipo()==Tipo.ARCHIVO) for(String fid:r) {
                EvaluationFile f;
                try { f=archivos.findById(Long.parseLong(fid)).orElseThrow(); }
                catch(RuntimeException ex) { throw new IllegalArgumentException("El archivo de respuesta no es válido"); }
                if(f.getIntento()==null || !f.getIntento().getId().equals(intento.getId()) || !p.id().equals(f.getIdPregunta()))
                    throw new AccessDeniedException("El archivo no pertenece a esta respuesta");
            }
        }
    }
    @Transactional
    public Intento entregar(Long id,Authentication auth) {
        EvaluationAttempt i=propio(id,auth);EvaluationEnrollment p=bloquearParticipante(i);
        i=locks.bloquearIntento(id);
        if(i.getEstado().equals("EN_CURSO")) {
            boolean vencido=!ahora().isBefore(i.getVenceEn());
            if(!vencido) for(Pregunta q:preguntas(i.getEvaluacion())) if(q.obligatoria()) {
                List<String> r=respuestas(i).getOrDefault(q.id(),List.of());
                if(r.isEmpty() || r.stream().allMatch(String::isBlank)) throw new IllegalArgumentException("Responda las preguntas obligatorias antes de entregar");
            }
            completar(i,p);
        }
        return alumno(i,p,false);
    }
    private void cerrarSiVencido(EvaluationAttempt i,EvaluationEnrollment p) {
        if(i.getEstado().equals("EN_CURSO") && !ahora().isBefore(i.getVenceEn())) completar(i,p);
    }
    private void completar(EvaluationAttempt i,EvaluationEnrollment p) {
        EvaluationGrading.Correccion c=corrector.corregir(preguntas(i.getEvaluacion()),respuestas(i));
        i.setPuntos(json.valueToTree(c.puntos()));i.setPendientes(json.valueToTree(c.pendientes()));
        i.setEstado(c.pendientes().isEmpty()?"CORREGIDO":"PENDIENTE_REVISION");
        i.setEntregadoEn(ahora().isBefore(i.getVenceEn())?ahora():i.getVenceEn());
        intentos.saveAndFlush(i);academico.marcarEntregada(i.getEntrega(),i.getEntregadoEn());
        List<EvaluationAttempt> todos=intentos.findByEntregaIdOrderByNumeroAsc(p.getId());
        if(todos.size()>=i.getEvaluacion().getIntentosMaximos() || !ahora().isBefore(i.getEvaluacion().getCierre())) sellar(p);
        consolidar(p);
        academico.notificarDocente(i.getEvaluacion().getAsignacion(),"Evaluación entregada: "+i.getEvaluacion().getTitulo()
            +(c.pendientes().isEmpty()?".":". Requiere revisión docente."));
    }
    private void sellar(EvaluationEnrollment p) {
        if(p.getFinalizadoEn()==null) { p.setFinalizadoEn(ahora());participantes.saveAndFlush(p); }
    }
    @Transactional
    public void finalizar(Long id,Authentication auth) {
        Evaluation e=buscar(id);Estudiante est=academico.alumno(auth);exigirMatricula(e,est);
        EntregaTarea entrega=academico.entrega(e.getTarea().getId(),est.getId());
        EvaluationEnrollment p=altaParticipante(e,entrega);
        List<EvaluationAttempt> todos=intentos.findByEntregaIdOrderByNumeroAsc(p.getId());
        for(EvaluationAttempt i:todos) cerrarSiVencido(i,p);
        if(todos.isEmpty() || todos.stream().anyMatch(i->i.getEstado().equals("EN_CURSO")))
            throw new IllegalArgumentException("Entregue un intento antes de finalizar la evaluación");
        sellar(p);consolidar(p);
    }
    private boolean resultadoVisible(Evaluation e) {
        return e.getPublicacionResultados().equals("INMEDIATO") || e.isResultadosPublicados()
            || (e.getPublicacionResultados().equals("AL_CIERRE")&&!ahora().isBefore(e.getCierre()));
    }
    private void consolidar(EvaluationEnrollment p) {
        if(p.getFinalizadoEn()==null || p.getEntrega().getNota()!=null || !resultadoVisible(p.getEvaluacion())) return;
        List<EvaluationAttempt> todos=intentos.findByEntregaIdOrderByNumeroAsc(p.getId());
        if(todos.isEmpty() || todos.stream().anyMatch(i->!i.getEstado().equals("CORREGIDO"))) return;
        EvaluationAttempt mejor=todos.stream().max(Comparator.comparing(this::suma)).orElseThrow();
        BigDecimal nota=corrector.nota(suma(mejor),corrector.total(preguntas(p.getEvaluacion())));
        academico.consolidar(p.getEntrega(),nota,p.getEvaluacion().getCreadoPor());
    }
    private BigDecimal suma(EvaluationAttempt i) { return puntos(i).values().stream().reduce(BigDecimal.ZERO,BigDecimal::add); }
    @Transactional
    public Intento revisar(Long id,Revisar req,Authentication auth) {
        EvaluationAttempt i=intentos.findById(id).orElseThrow();acceso.paraGestion(i.getEvaluacion().getId(),auth,false);
        EvaluationEnrollment p=bloquearParticipante(i);i=locks.bloquearIntento(id);
        if(p.getEntrega().getNota()!=null) throw new IllegalArgumentException("La nota ya está consolidada; utilice una solicitud de cambio a Secretaría");
        if(!i.getEstado().equals("PENDIENTE_REVISION")) throw new IllegalArgumentException("Este intento no tiene preguntas pendientes de revisión");
        List<String> pendientes=pendientes(i);
        if(!new HashSet<>(pendientes).equals(req.puntos().keySet())) throw new IllegalArgumentException("Debe revisar exactamente las preguntas pendientes");
        Map<String,Pregunta> ps=preguntas(i.getEvaluacion()).stream().collect(Collectors.toMap(Pregunta::id,q->q));
        Map<String,BigDecimal> puntuaciones=new LinkedHashMap<>(puntos(i));
        for(var entry:req.puntos().entrySet()) {
            if(entry.getValue().compareTo(ps.get(entry.getKey()).puntos())>0) throw new IllegalArgumentException("El puntaje excede el máximo de la pregunta");
            puntuaciones.put(entry.getKey(),entry.getValue());
        }
        i.setPuntos(json.valueToTree(puntuaciones));i.setPendientes(json.createArrayNode());i.setEstado("CORREGIDO");
        i.setRevisadoPor(academico.actor(auth));i.setRevisadoEn(ahora());i.setObservacion(req.observacion());
        intentos.saveAndFlush(i);consolidar(p);return alumno(i,p,true);
    }
    @Transactional(readOnly=true)
    public Intento verRevision(Long id,Authentication auth) {
        EvaluationAttempt i=intentos.findById(id).orElseThrow();acceso.paraGestion(i.getEvaluacion().getId(),auth,false);
        return alumno(i,participantes.findById(i.getEntrega().getId()).orElseThrow(),true);
    }
    @Transactional
    public void publicarResultados(Long id,Authentication auth) {
        Evaluation e=acceso.paraGestion(id,auth,true);
        if(!e.getEstado().equals("PUBLICADA")) throw new IllegalArgumentException("La evaluación no está publicada");
        e.setResultadosPublicados(true);evaluaciones.saveAndFlush(e);
        for(EvaluationEnrollment p:participantes.findByEvaluacionId(id)) {
            academico.bloquearEntrega(p.getId());locks.refrescarParticipante(p);consolidar(p);
        }
    }
    private Intento alumno(EvaluationAttempt i,EvaluationEnrollment p,boolean docente) {
        Evaluation e = i.getEvaluacion();
        List<Pregunta> ps = preguntas(e);
        var publicas = EvaluationQuestionMapper.paraResolver(ps, i.getId(), e.isMezclarPreguntas(), e.isMezclarOpciones());
        boolean visible=docente || (resultadoVisible(e)&&i.getEstado().equals("CORREGIDO"));
        // Incluso con resultado inmediato, las claves se revelan solo al cerrar toda la ventana:
        // de otro modo un alumno con intentos extra podría consultar respuestas del primero.
        boolean revelar=docente || (visible&&e.isMostrarCorrectas()&&!ahora().isBefore(e.getCierre()));
        Map<String,List<String>> claves=revelar?ps.stream().collect(Collectors.toMap(Pregunta::id,Pregunta::correctas)):Map.of();
        return new Intento(i.getId(),e.getId(),e.getTitulo(),e.getInstrucciones(),i.getNumero(),e.getIntentosMaximos(),i.getEstado(),
            i.getIniciadoEn(),i.getVenceEn(),ahora(),i.getEntregadoEn(),i.getRevision(),publicas,respuestas(i),
            visible?puntos(i):Map.of(),docente?pendientes(i):List.of(),corrector.total(ps),visible?suma(i):null,
            p.getEntrega().getNota(),claves,p.getFinalizadoEn()!=null);
    }
    @Transactional
    public void cerrarVencido(Long id) {
        EvaluationAttempt i=intentos.findById(id).orElse(null);if(i==null)return;
        EvaluationEnrollment p=bloquearParticipante(i);i=locks.bloquearIntento(id);cerrarSiVencido(i,p);
    }
    @Transactional
    public void cerrarParticipante(Long id) {
        academico.bloquearEntrega(id);EvaluationEnrollment p=participantes.findById(id).orElseThrow();
        if(ahora().isBefore(p.getEvaluacion().getCierre()))return;
        for(EvaluationAttempt i:intentos.findByEntregaIdOrderByNumeroAsc(id)) cerrarSiVencido(i,p);
        sellar(p);consolidar(p);
    }
}
