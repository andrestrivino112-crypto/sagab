import { crearEstudianteFicticio } from './estudiante.js';

/**
 * Puerto FuenteEstudiantes: `lotes(total, tamano, inicio)` devuelve un iterador PEREZOSO de
 * { numero, desde, estudiantes }. Otra fuente (CSV, base de datos) puede sustituirla sin tocar
 * el caso de uso.
 */
export class GeneradorEstudiantes {
  *lotes(total, tamano, inicio) {
    let numero = 0;
    for (let hecho = 0; hecho < total; hecho += tamano) {
      const cantidad = Math.min(tamano, total - hecho);
      const estudiantes = new Array(cantidad);
      for (let i = 0; i < cantidad; i++) estudiantes[i] = crearEstudianteFicticio(inicio + hecho + i);
      yield { numero: ++numero, desde: hecho + 1, estudiantes };
    }
  }
}
