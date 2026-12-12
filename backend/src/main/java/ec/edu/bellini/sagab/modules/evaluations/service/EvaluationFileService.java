package ec.edu.bellini.sagab.modules.evaluations.service;

import ec.edu.bellini.sagab.modules.evaluations.dto.EvaluationDtos.*;
import ec.edu.bellini.sagab.modules.evaluations.dto.response.EvaluationResponses.*;
import ec.edu.bellini.sagab.modules.evaluations.entity.*;
import ec.edu.bellini.sagab.modules.evaluations.integration.*;
import ec.edu.bellini.sagab.modules.evaluations.repository.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.util.NoSuchElementException;

@Service
public class EvaluationFileService {
    private final EvaluationRepository evaluaciones;
    private final EvaluationAttemptRepository intentos;
    private final EvaluationFileRepository archivos;
    private final EvaluationLocks locks;
    private final EvaluationService flujo;
    private final EvaluationAcademicBridge academico;
    private final EvaluationStorageBridge storage;
    public EvaluationFileService(EvaluationRepository evaluaciones,EvaluationAttemptRepository intentos,
        EvaluationFileRepository archivos,EvaluationLocks locks,EvaluationService flujo,EvaluationAcademicBridge academico,EvaluationStorageBridge storage) {
        this.evaluaciones=evaluaciones;this.intentos=intentos;this.archivos=archivos;this.locks=locks;
        this.flujo=flujo;this.academico=academico;this.storage=storage;
    }
    @Transactional
    public Archivo imagen(Long id,MultipartFile file,Authentication auth) {
        Evaluation e=evaluaciones.bloquear(id).orElseThrow();academico.exigirGestion(e.getAsignacion(),auth);
        if(!e.getEstado().equals("BORRADOR")) throw new IllegalArgumentException("La evaluación publicada no se puede modificar");
        return guardar(e,null,null,file,true,auth);
    }
    @Transactional
    public Archivo respuesta(Long id,String pregunta,MultipartFile file,Authentication auth) {
        EvaluationAttempt i=intentos.findById(id).orElseThrow();
        if(!i.getEntrega().getEstudiante().getId().equals(academico.alumno(auth).getId())) throw new AccessDeniedException("No autorizado");
        academico.bloquearEntrega(i.getEntrega().getId());i=locks.bloquearIntento(id);
        if(!i.getEstado().equals("EN_CURSO") || !flujo.ahora().isBefore(i.getVenceEn()))
            throw new IllegalArgumentException("El intento ya no admite archivos");
        if(flujo.preguntas(i.getEvaluacion()).stream().noneMatch(p->p.id().equals(pregunta)&&p.tipo()==Tipo.ARCHIVO))
            throw new IllegalArgumentException("La pregunta no admite archivos");
        return guardar(i.getEvaluacion(),i,pregunta,file,false,auth);
    }
    private Archivo guardar(Evaluation e,EvaluationAttempt i,String pregunta,MultipartFile file,boolean imagen,Authentication auth) {
        var subido=storage.subir(e.getId(),file,imagen);EvaluationFile a=new EvaluationFile();a.setEvaluacion(e);a.setIntento(i);
        a.setIdPregunta(pregunta);a.setClave(subido.clave());a.setNombre(subido.nombre());a.setMime(subido.mime());
        a.setBytes(subido.bytes());a.setCreadoPor(academico.actor(auth));a=archivos.saveAndFlush(a);
        return new Archivo(a.getId(),a.getNombre(),a.getMime(),a.getBytes());
    }
    @Transactional(readOnly = true)
    public byte[] imagenDeHoja(long id, long archivo, Authentication auth) {
        EvaluationFile imagen = archivos.findById(archivo).orElseThrow();
        var e = imagen.getEvaluacion();
        academico.exigirGestion(e.getAsignacion(), auth);
        if (e.getId() != id || imagen.getIntento() != null || !imagen.getMime().startsWith("image/")
                || flujo.preguntas(e).stream().noneMatch(p -> Long.valueOf(archivo).equals(p.idImagen()))) {
            throw new NoSuchElementException("Imagen no disponible");
        }
        return storage.leerImagen(imagen.getClave());
    }

    @Transactional(readOnly=true)
    public String descarga(Long id,Authentication auth) {
        EvaluationFile a=archivos.findById(id).orElseThrow(()->new NoSuchElementException("El archivo no está disponible"));
        if(academico.esSuperAdmin(auth) || academico.tieneRol(auth,"DOCENTE")) {
            academico.exigirGestion(a.getEvaluacion().getAsignacion(),auth);
        } else {
            var est=academico.alumno(auth);
            if(a.getIntento()!=null) {
                if(!a.getIntento().getEntrega().getEstudiante().getId().equals(est.getId())) throw new AccessDeniedException("No autorizado");
            } else {
                Evaluation e=a.getEvaluacion();
                if(!e.getEstado().equals("PUBLICADA") || est.getParalelo()==null
                    || !est.getParalelo().getId().equals(e.getAsignacion().getParalelo().getId())
                    || flujo.ahora().isBefore(e.getApertura())) throw new AccessDeniedException("No autorizado");
                if(flujo.preguntas(e).stream().noneMatch(p->id.equals(p.idImagen()))) throw new AccessDeniedException("No autorizado");
            }
        }
        return storage.descarga(a.getClave());
    }
}
