/**
 * Casos de uso "consultar" y "registrar" contra el servicio SOAP. Depende de puertos:
 * `sobres` construye y lee los mensajes; `gateway.intercambiar(xml)` los transporta.
 * Devuelve también el XML enviado y recibido para poder mostrarlo en pantalla.
 */
export class Integracion {
  constructor({ crearGateway, sobres }) {
    this.crearGateway = crearGateway;
    this.sobres = sobres;
  }

  consultar({ usuario, clave, codigo }) {
    return this.#llamar(usuario, clave, this.sobres.consulta(codigo), this.sobres.leerConsulta);
  }

  registrar({ usuario, clave, estudiante }) {
    return this.#llamar(usuario, clave, this.sobres.registro(estudiante), this.sobres.leerRegistro);
  }

  async #llamar(usuario, clave, peticion, leer) {
    const { status, texto } = await this.crearGateway(usuario, clave).intercambiar(peticion);
    const { falla, datos } = leer(texto);
    return {
      ok: status === 200 && !falla,
      status,
      datos: datos ?? null,
      falla: falla ?? null,
      peticion: this.sobres.ocultarSecretos(peticion),
      respuesta: this.sobres.ocultarSecretos(texto),
    };
  }
}
