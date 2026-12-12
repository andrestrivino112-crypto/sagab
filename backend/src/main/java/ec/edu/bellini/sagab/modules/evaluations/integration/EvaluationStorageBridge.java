package ec.edu.bellini.sagab.modules.evaluations.integration;

import ec.edu.bellini.sagab.modules.storage.service.FileValidationService;
import ec.edu.bellini.sagab.modules.storage.service.StorageService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import java.util.Locale;
import java.util.Set;

@Component
public class EvaluationStorageBridge {
    public record Subido(String clave,String nombre,String mime,long bytes) {}
    private final FileValidationService validacion;
    private final StorageService storage;
    private final long maxBytes;
    public EvaluationStorageBridge(FileValidationService validacion,StorageService storage,
            @Value("${sagab.uploads.max-mb-deberes}") long maxMb) {
        this.validacion=validacion;this.storage=storage;this.maxBytes=maxMb*1024*1024;
    }
    public Subido subir(Long evaluacion,MultipartFile archivo,boolean imagen) {
        String nombre=archivo.getOriginalFilename()==null?"archivo":archivo.getOriginalFilename();
        if(nombre.length()>255 || nombre.indexOf('\r')>=0 || nombre.indexOf('\n')>=0)
            throw new IllegalArgumentException("Nombre de archivo inválido");
        String extension=nombre.contains(".")?nombre.substring(nombre.lastIndexOf('.')).toLowerCase(Locale.ROOT):"";
        if(imagen && !Set.of(".png",".jpg",".jpeg",".webp").contains(extension))
            throw new IllegalArgumentException("La pregunta admite imágenes PNG, JPG o WEBP");
        var r=imagen?validacion.validarComprobante(archivo,Math.min(maxBytes,5*1024*1024)):validacion.validarDeber(archivo,maxBytes);
        if(imagen && r.tipo()!=FileValidationService.TipoArchivo.IMAGEN) throw new IllegalArgumentException("El archivo debe contener una imagen");
        String clave=storage.generarClave("evaluaciones/"+evaluacion, nombre);storage.subir(clave,r.contenido(),r.mimeType());
        if(TransactionSynchronizationManager.isSynchronizationActive())
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) {
                    if(status!=STATUS_COMMITTED) storage.eliminar(clave);
                }
            });
        return new Subido(clave,nombre,r.mimeType(),r.contenido().length);
    }
    public byte[] leerImagen(String clave) {
        return storage.leerPrivado(clave, 5 * 1024 * 1024);
    }

    public String descarga(String clave) { return storage.urlDescargaTemporal(clave); }
}
