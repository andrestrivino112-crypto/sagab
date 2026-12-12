# Peticiones y respuestas REST y SOAP

Respuestas reales de una instancia local con datos ficticios. El token y el enlace de activación se ocultan. La colección importable es `sagab-insomnia.json`.

## REST

### 01 · Iniciar sesión

`POST /api/auth/login`

```json
{
  "usuario": "{{ _.usuario }}",
  "password": "{{ _.clave }}"
}
```

Respuesta:

```json
HTTP 200

{
  "accessToken": "<token>",
  "tokenType": "Bearer",
  "expiraEnMinutos": 15,
  "nombre": "Admin Demostracion",
  "roles": [
    "SUPER_ADMIN"
  ],
  "debeCambiarClave": false
}
```

### 02 · Paralelos (tabla relacionada del select)

`GET /api/v1/paralelos`

Respuesta:

```json
HTTP 200

[
  {
    "id": 1,
    "nivel": "1° BGU",
    "seccion": "A",
    "anioLectivo": "2025-2026",
    "etiqueta": "1° BGU A"
  },
  {
    "id": 2,
    "nivel": "1° BGU",
    "seccion": "B",
    "anioLectivo": "2025-2026",
    "etiqueta": "1° BGU B"
  },
  {
    "id": 3,
    "nivel": "2° BGU",
    "seccion": "A",
    "anioLectivo": "2025-2026",
    "etiqueta": "2° BGU A"
  },
  {
    "id": 4,
    "nivel": "2° BGU",
    "seccion": "B",
    "anioLectivo": "2025-2026",
    "etiqueta": "2° BGU B"
  },
  {
    "id": 5,
    "nivel": "3° BGU",
    "seccion": "A",
    "anioLectivo": "2025-2026",
    "etiqueta": "3° BGU A"
  },
  {
    "id": 6,
    "nivel": "3° BGU",
    "seccion": "B",
    "anioLectivo": "2025-2026",
    "etiqueta": "3° BGU B"
  }
]
```

### 03 · Crear matrícula (201 + Location)

`POST /api/v1/matriculas`

```json
{
  "estudianteNombres": "Lucia Ensayo",
  "estudianteApellidos": "Coleccion Ficticia",
  "estudianteCedula": "1710051507",
  "fechaNacimiento": "2010-05-14",
  "genero": "F",
  "nivel": "1° BGU",
  "seccion": "A",
  "anioLectivo": "2025-2026",
  "direccion": "Calle Ficticia 100 y Ejemplo",
  "telefonoEstudiante": "0990000300",
  "tipoSangre": "O+",
  "representanteNombres": "Representante Demo",
  "representanteApellidos": "Coleccion Ficticia",
  "representanteCedula": "0910051507",
  "parentesco": "Madre",
  "representanteEmail": "representante.rest5150@example.com",
  "representanteTelefono": "0990000301",
  "contactoEmergencia": "Contacto Demo 0990000302",
  "documentos": [
    "cedula_est",
    "partida",
    "foto",
    "conducta"
  ]
}
```

Respuesta:

```json
HTTP 201
Location: /api/v1/matriculas/4

{
  "idEstudiante": 4,
  "codigo": "EST-0004",
  "usuarioEstudiante": "lucia.coleccion",
  "canalActivacion": "ADMIN_LINK",
  "enlaceActivacion": "[oculto]"
}
```

### 04 · Crear repetida (409 por UNIQUE)

`POST /api/v1/matriculas`

```json
{
  "estudianteNombres": "Lucia Ensayo",
  "estudianteApellidos": "Coleccion Ficticia",
  "estudianteCedula": "1710051507",
  "fechaNacimiento": "2010-05-14",
  "genero": "F",
  "nivel": "1° BGU",
  "seccion": "A",
  "anioLectivo": "2025-2026",
  "direccion": "Calle Ficticia 100 y Ejemplo",
  "telefonoEstudiante": "0990000300",
  "tipoSangre": "O+",
  "representanteNombres": "Representante Demo",
  "representanteApellidos": "Coleccion Ficticia",
  "representanteCedula": "0910051507",
  "parentesco": "Madre",
  "representanteEmail": "representante.rest5150@example.com",
  "representanteTelefono": "0990000301",
  "contactoEmergencia": "Contacto Demo 0990000302",
  "documentos": [
    "cedula_est",
    "partida",
    "foto",
    "conducta"
  ]
}
```

Respuesta:

```json
HTTP 409

{
  "timestamp": "2026-12-11T22:11:14.488356962-05:00",
  "status": 409,
  "mensaje": "Ya existe un estudiante matriculado con esa cédula",
  "errores": {
    "estudianteCedula": "Ya existe un estudiante matriculado con esa cédula"
  }
}
```

### 05 · Crear inválida (400 con error por campo)

`POST /api/v1/matriculas`

```json
{
  "estudianteNombres": "A1",
  "estudianteApellidos": "Coleccion Ficticia",
  "estudianteCedula": "123",
  "fechaNacimiento": "2010-05-14",
  "genero": "F",
  "nivel": "1° BGU",
  "seccion": "A",
  "anioLectivo": "2025-2026",
  "direccion": "Calle Ficticia 100 y Ejemplo",
  "telefonoEstudiante": "0990000300",
  "tipoSangre": "O+",
  "representanteNombres": "Representante Demo",
  "representanteApellidos": "Coleccion Ficticia",
  "representanteCedula": "0910051507",
  "parentesco": "Madre",
  "representanteEmail": "correo-malo",
  "representanteTelefono": "0990000301",
  "contactoEmergencia": "Contacto Demo 0990000302",
  "documentos": []
}
```

Respuesta:

```json
HTTP 400

{
  "timestamp": "2026-12-11T22:11:16.267090113-05:00",
  "status": 400,
  "mensaje": "estudianteCedula: La cédula tiene 10 dígitos",
  "errores": {
    "estudianteCedula": "La cédula tiene 10 dígitos",
    "documentos": "Confirme los 4 documentos",
    "estudianteNombres": "Entre 3 y 80 caracteres",
    "representanteEmail": "Correo no válido"
  }
}
```

### 06 · Listar matrículas

`GET /api/v1/matriculas?pagina=0&tamano=5&orden=RECIENTES`

Respuesta:

```json
HTTP 200

{
  "contenido": [
    {
      "idEstudiante": 4,
      "codigo": "EST-0004",
      "nombreCompleto": "Coleccion Ficticia Lucia Ensayo",
      "cedula": "1710051507",
      "genero": "F",
      "curso": "1° BGU",
      "paralelo": "A",
      "anioLectivo": "2025-2026",
      "representanteNombres": "Representante Demo",
      "representanteApellidos": "Coleccion Ficticia",
      "representanteEmail": "representante.rest5150@example.com",
      "representanteTelefono": "0990000301",
      "fechaMatricula": "2026-12-12T03:11:13.973215Z",
      "origen": "SAGAB"
    },
    {
      "idEstudiante": 3,
      "codigo": "EST-0003",
      "nombreCompleto": "Muestra Ficticia Valeria Sofia",
      "cedula": "1700001041",
      "genero": "F",
      "curso": "1° BGU",
      "paralelo": "A",
      "anioLectivo": "2025-2026",
      "representanteNombres": "Carmen Elena",
      "representanteApellidos": "Muestra Ficticia",
      "representanteEmail": "representante@example.com",
      "representanteTelefono": "0990000001",
      "fechaMatricula": "2026-12-12T02:37:04.758937Z",
      "origen": "SOAP_EXTERNO"
    },
    {
      "idEstudiante": 2,
      "codigo": "EST-0002",
      "nombreCompleto": "Muestra Ficticia Valeria Sofia",
      "cedula": "1700001033",
      "genero": "F",
      "curso": "1° BGU",
      "paralelo": "A",
      "anioLectivo": "2025-2026",
      "representanteNombres": "Carmen Elena",
      "representanteApellidos": "Muestra Ficticia",
      "representanteEmail": "representante@example.com",
      "representanteTelefono": "0990000001",
      "fechaMatricula": "2026-12-12T02:37:04.303018Z",
      "origen": "SOAP_EXTERNO"
    }
  ],
  "pagina": 0,
  "tamano": 5,
  "totalElementos": 3,
  "totalPaginas": 1
}
```

### 07 · Obtener por id

`GET /api/v1/matriculas/{{ _.id }}`

Respuesta:

```json
HTTP 200

{
  "idEstudiante": 4,
  "codigo": "EST-0004",
  "nombreCompleto": "Coleccion Ficticia Lucia Ensayo",
  "cedula": "1710051507",
  "fechaNacimiento": "2010-05-14",
  "genero": "F",
  "curso": "1° BGU",
  "paralelo": "A",
  "anioLectivo": "2025-2026",
  "telefono": "0990000300",
  "tipoSangre": "O+",
  "condicionMedica": null,
  "institucionProcedencia": null,
  "contactoEmergencia": "Contacto Demo 0990000302",
  "documentosEntregados": [
    "cedula_est",
    "partida",
    "foto",
    "conducta"
  ],
  "representanteNombres": "Representante Demo",
  "representanteApellidos": "Coleccion Ficticia",
  "representanteCedula": "0910051507",
  "parentesco": "Madre",
  "representanteEmail": "representante.rest5150@example.com",
  "representanteTelefono": "0990000301",
  "direccion": "Calle Ficticia 100 y Ejemplo",
  "fechaMatricula": "2026-12-12T03:11:13.973215Z"
}
```

### 08 · Editar matrícula

`PUT /api/v1/matriculas/{{ _.id }}`

```json
{
  "direccion": "Avenida Ficticia 200 y Muestra",
  "telefonoEstudiante": "0990000303",
  "contactoEmergencia": "Contacto Demo 0990000304",
  "institucionProcedencia": "Escuela de Ejemplo",
  "tipoSangre": "A+",
  "condicionMedica": ""
}
```

Respuesta:

```json
HTTP 200

{
  "idEstudiante": 4,
  "codigo": "EST-0004",
  "nombreCompleto": "Coleccion Ficticia Lucia Ensayo",
  "cedula": "1710051507",
  "fechaNacimiento": "2010-05-14",
  "genero": "F",
  "curso": "1° BGU",
  "paralelo": "A",
  "anioLectivo": "2025-2026",
  "telefono": "0990000303",
  "tipoSangre": "A+",
  "condicionMedica": null,
  "institucionProcedencia": "Escuela de Ejemplo",
  "contactoEmergencia": "Contacto Demo 0990000304",
  "documentosEntregados": [
    "cedula_est",
    "partida",
    "foto",
    "conducta"
  ],
  "representanteNombres": "Representante Demo",
  "representanteApellidos": "Coleccion Ficticia",
  "representanteCedula": "0910051507",
  "parentesco": "Madre",
  "representanteEmail": "representante.rest5150@example.com",
  "representanteTelefono": "0990000301",
  "direccion": "Avenida Ficticia 200 y Muestra",
  "fechaMatricula": "2026-12-12T03:11:13.973215Z"
}
```

### 09 · Retirar matrícula (204)

`DELETE /api/v1/matriculas/{{ _.id }}`

Respuesta:

```
HTTP 204
```

### 10 · No existe (404)

`GET /api/v1/matriculas/999999999`

Respuesta:

```json
HTTP 404

{
  "timestamp": "2026-12-11T22:11:16.669736747-05:00",
  "status": 404,
  "mensaje": "Matrícula no disponible"
}
```

### 11 · Sin token (401)

`GET /api/v1/matriculas`

Respuesta:

```json
HTTP 401

{
  "timestamp": "2026-12-11T22:11:16.676851397-05:00",
  "status": 401,
  "mensaje": "Debe iniciar sesión para acceder a este recurso"
}
```

## SOAP

### 01 · WSDL publicado

`GET /api/soap/matriculas.wsdl`

Respuesta:

```xml
HTTP 200

<?xml version="1.0" encoding="UTF-8" standalone="no"?><wsdl:definitions xmlns:wsdl="http://schemas.xmlsoap.org/wsdl/" xmlns:sch="http://bellini.edu.ec/sagab/matriculas" xmlns:soap="http://schemas.xmlsoap.org/wsdl/soap/" xmlns:tns="http://bellini.edu.ec/sagab/matriculas" targetNamespace="http://bellini.edu.ec/sagab/matriculas">
  <wsdl:types>
    <xs:schema xmlns:xs="http://www.w3.org/2001/XMLSchema" elementFormDefault="qualified" targetNamespace="http://bellini.edu.ec/sagab/matriculas">

  <xs:element name="importarMatriculasRequest">
    <xs:complexType>
      <xs:sequence>
        <xs:element maxOccurs="100" name="estudiante" type="tns:estudiante"/>
      </xs:sequence>
    </xs:complexType>
  </xs:element>

  <xs:element name="importarMatriculasResponse">
    <xs:complexType>
      <xs:sequence>
        <xs:element name="total" type="xs:int"/>
        <xs:element maxOccurs="100" minOccurs="0" name="matricula" type="tns:matricula"/>
      </xs:sequence>
    </xs:complexType>
  </xs:element>

  <!-- Consulta de un registro por su código institucional. -->
  <xs:element name="consultarMatriculaRequest">
    <xs:complexType>
      <xs:sequence>
        <xs:element name="codigo">
          <xs:simpleType>
            <xs:restriction base="xs:string">
              <xs:pattern value="EST-[0-9]{4,9}"/>
            </xs:restriction>
          </xs:simpleType>
        </xs:element>
      </xs:sequence>
    </xs:complexType>
  </xs:element>

  <xs:element name="consultarMatriculaResponse">
    <xs:complexType>
      <xs:sequence>
        <xs:element name="codigo" type="xs:string"/>
        <xs:element name="nombres" type="xs:string"/>
        <xs:element name="apellidos" type="xs:string"/>
        <xs:element name="nivel" type="xs:string"/>
        <xs:element name="seccion" type="xs:string"/>
        <xs:element name="anioLectivo" type="xs:string"/>
        <xs:element name="activo" type="xs:boolean"/>
        <xs:element name="origen" type="xs:string"/>
      </xs:sequence>
    </xs:complexType>
  </xs:element>

  <!-- Pruebas de capacidad; el máximo lo aplica el servicio. Deshabilitada por defecto. -->
  <xs:element name="cargarMatriculasMasivasRequest">
    <xs:complexType>
      <xs:sequence>
        <xs:element maxOccurs="unbounded" name="estudiante" type="tns:estudiante"/>
      </xs:sequence>
    </xs:complexType>
  </xs:element>

  <xs:element name="cargarMatriculasMasivasResponse">
    <xs:complexType>
      <xs:sequence>
        <xs:element name="total" type="xs:int"/>
        <xs:element name="milisegundos" type="xs:long"/>
      </xs:sequence>
    </xs:complexType>
  </xs:element>

  <xs:complexType name="estudiante">
    <xs:sequence>
      <xs:element name="estudianteNombres" type="xs:string"/>
      <xs:element name="estudianteApellidos" type="xs:string"/>
      <xs:element name="estudianteCedula" type="xs:string"/>
      <xs:element name="fechaNacimiento" type="xs:date"/>
      <xs:element name="genero" type="xs:string"/>
      <xs:elem
…
```

### 02 · consultarMatricula

`POST /api/soap`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" xmlns:m="http://bellini.edu.ec/sagab/matriculas">
  <s:Body>
    <m:consultarMatriculaRequest>
      <m:codigo>{{ _.codigo }}</m:codigo>
    </m:consultarMatriculaRequest>
  </s:Body>
</s:Envelope>
```

Respuesta:

```xml
HTTP 200

<SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/"><SOAP-ENV:Header/><SOAP-ENV:Body><ns2:consultarMatriculaResponse xmlns:ns2="http://bellini.edu.ec/sagab/matriculas"><ns2:codigo>EST-0004</ns2:codigo><ns2:nombres>Lucia Ensayo</ns2:nombres><ns2:apellidos>Coleccion Ficticia</ns2:apellidos><ns2:nivel>1° BGU</ns2:nivel><ns2:seccion>A</ns2:seccion><ns2:anioLectivo>2025-2026</ns2:anioLectivo><ns2:activo>true</ns2:activo><ns2:origen>SAGAB</ns2:origen></ns2:consultarMatriculaResponse></SOAP-ENV:Body></SOAP-ENV:Envelope>
```

### 03 · consultarMatricula inexistente (Fault)

`POST /api/soap`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" xmlns:m="http://bellini.edu.ec/sagab/matriculas">
  <s:Body>
    <m:consultarMatriculaRequest>
      <m:codigo>EST-999999999</m:codigo>
    </m:consultarMatriculaRequest>
  </s:Body>
</s:Envelope>
```

Respuesta:

```xml
HTTP 500

<SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/"><SOAP-ENV:Header/><SOAP-ENV:Body><SOAP-ENV:Fault><faultcode>SOAP-ENV:Client</faultcode><faultstring xml:lang="es">No existe un estudiante con ese código.</faultstring></SOAP-ENV:Fault></SOAP-ENV:Body></SOAP-ENV:Envelope>
```

### 04 · consultarMatricula con formato inválido (Fault)

`POST /api/soap`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" xmlns:m="http://bellini.edu.ec/sagab/matriculas">
  <s:Body>
    <m:consultarMatriculaRequest>
      <m:codigo>123</m:codigo>
    </m:consultarMatriculaRequest>
  </s:Body>
</s:Envelope>
```

Respuesta:

```xml
HTTP 500

<SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/"><SOAP-ENV:Header/><SOAP-ENV:Body><SOAP-ENV:Fault><faultcode>SOAP-ENV:Client</faultcode><faultstring xml:lang="es">La solicitud no cumple el contrato XSD del servicio.</faultstring></SOAP-ENV:Fault></SOAP-ENV:Body></SOAP-ENV:Envelope>
```

### 05 · Registrar (importarMatriculas)

`POST /api/soap`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" xmlns:m="http://bellini.edu.ec/sagab/matriculas">
  <s:Body>
    <m:importarMatriculasRequest>
      <m:estudiante>
        <m:estudianteNombres>Mateo Ensayo</m:estudianteNombres>
        <m:estudianteApellidos>Coleccion Ficticia</m:estudianteApellidos>
        <m:estudianteCedula>1710062603</m:estudianteCedula>
        <m:fechaNacimiento>2010-05-14</m:fechaNacimiento>
        <m:genero>F</m:genero>
        <m:nivel>1° BGU</m:nivel>
        <m:seccion>A</m:seccion>
        <m:anioLectivo>2025-2026</m:anioLectivo>
        <m:direccion>Calle Ficticia 100 y Ejemplo</m:direccion>
        <m:telefonoEstudiante>0990000300</m:telefonoEstudiante>
        <m:tipoSangre>O+</m:tipoSangre>
        <m:representanteNombres>Representante Demo</m:representanteNombres>
        <m:representanteApellidos>Coleccion Ficticia</m:representanteApellidos>
        <m:representanteCedula>0910062603</m:representanteCedula>
        <m:parentesco>Madre</m:parentesco>
        <m:representanteEmail>representante.soap6260@example.com</m:representanteEmail>
        <m:representanteTelefono>0990000301</m:representanteTelefono>
        <m:contactoEmergencia>Contacto Demo 0990000302</m:contactoEmergencia>
        <m:documento>cedula_est</m:documento>
        <m:documento>partida</m:documento>
        <m:documento>foto</m:documento>
        <m:documento>conducta</m:documento>
      </m:estudiante>
    </m:importarMatriculasRequest>
  </s:Body>
</s:Envelope>
```

Respuesta:

```xml
HTTP 200

<SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/"><SOAP-ENV:Header/><SOAP-ENV:Body><ns2:importarMatriculasResponse xmlns:ns2="http://bellini.edu.ec/sagab/matriculas"><ns2:total>1</ns2:total><ns2:matricula><ns2:idEstudiante>5</ns2:idEstudiante><ns2:codigo>EST-0005</ns2:codigo><ns2:usuarioEstudiante>mateo.coleccion</ns2:usuarioEstudiante><ns2:canalActivacion>ADMIN_LINK</ns2:canalActivacion><ns2:enlaceActivacion>[oculto]</ns2:enlaceActivacion></ns2:matricula></ns2:importarMatriculasResponse></SOAP-ENV:Body></SOAP-ENV:Envelope>
```

### 06 · Registrar con datos inválidos (Fault)

`POST /api/soap`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" xmlns:m="http://bellini.edu.ec/sagab/matriculas">
  <s:Body>
    <m:importarMatriculasRequest>
      <m:estudiante>
        <m:estudianteNombres>Mateo Ensayo</m:estudianteNombres>
        <m:estudianteApellidos>Coleccion Ficticia</m:estudianteApellidos>
        <m:estudianteCedula>1234567890</m:estudianteCedula>
        <m:fechaNacimiento>2010-05-14</m:fechaNacimiento>
        <m:genero>F</m:genero>
        <m:nivel>1° BGU</m:nivel>
        <m:seccion>A</m:seccion>
        <m:anioLectivo>2025-2026</m:anioLectivo>
        <m:direccion>Calle Ficticia 100 y Ejemplo</m:direccion>
        <m:telefonoEstudiante>0990000300</m:telefonoEstudiante>
        <m:tipoSangre>O+</m:tipoSangre>
        <m:representanteNombres>Representante Demo</m:representanteNombres>
        <m:representanteApellidos>Coleccion Ficticia</m:representanteApellidos>
        <m:representanteCedula>0910062603</m:representanteCedula>
        <m:parentesco>Madre</m:parentesco>
        <m:representanteEmail>correo-malo</m:representanteEmail>
        <m:representanteTelefono>0990000301</m:representanteTelefono>
        <m:contactoEmergencia>Contacto Demo 0990000302</m:contactoEmergencia>
        <m:documento>cedula_est</m:documento>
        <m:documento>partida</m:documento>
        <m:documento>foto</m:documento>
        <m:documento>conducta</m:documento>
      </m:estudiante>
    </m:importarMatriculasRequest>
  </s:Body>
</s:Envelope>
```

Respuesta:

```xml
HTTP 500

<SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/"><SOAP-ENV:Header/><SOAP-ENV:Body><SOAP-ENV:Fault><faultcode>SOAP-ENV:Client</faultcode><faultstring xml:lang="es">Estudiante 1: representanteEmail no es válido. No se guardó ninguna matrícula.</faultstring></SOAP-ENV:Fault></SOAP-ENV:Body></SOAP-ENV:Envelope>
```

### 07 · Registrar repetido (Fault por duplicado)

`POST /api/soap`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" xmlns:m="http://bellini.edu.ec/sagab/matriculas">
  <s:Body>
    <m:importarMatriculasRequest>
      <m:estudiante>
        <m:estudianteNombres>Mateo Ensayo</m:estudianteNombres>
        <m:estudianteApellidos>Coleccion Ficticia</m:estudianteApellidos>
        <m:estudianteCedula>1710062603</m:estudianteCedula>
        <m:fechaNacimiento>2010-05-14</m:fechaNacimiento>
        <m:genero>F</m:genero>
        <m:nivel>1° BGU</m:nivel>
        <m:seccion>A</m:seccion>
        <m:anioLectivo>2025-2026</m:anioLectivo>
        <m:direccion>Calle Ficticia 100 y Ejemplo</m:direccion>
        <m:telefonoEstudiante>0990000300</m:telefonoEstudiante>
        <m:tipoSangre>O+</m:tipoSangre>
        <m:representanteNombres>Representante Demo</m:representanteNombres>
        <m:representanteApellidos>Coleccion Ficticia</m:representanteApellidos>
        <m:representanteCedula>0910062603</m:representanteCedula>
        <m:parentesco>Madre</m:parentesco>
        <m:representanteEmail>representante.soap6260@example.com</m:representanteEmail>
        <m:representanteTelefono>0990000301</m:representanteTelefono>
        <m:contactoEmergencia>Contacto Demo 0990000302</m:contactoEmergencia>
        <m:documento>cedula_est</m:documento>
        <m:documento>partida</m:documento>
        <m:documento>foto</m:documento>
        <m:documento>conducta</m:documento>
      </m:estudiante>
    </m:importarMatriculasRequest>
  </s:Body>
</s:Envelope>
```

Respuesta:

```xml
HTTP 500

<SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/"><SOAP-ENV:Header/><SOAP-ENV:Body><SOAP-ENV:Fault><faultcode>SOAP-ENV:Client</faultcode><faultstring xml:lang="es">Estudiante 1: Ya existe un estudiante matriculado con esa cédula. No se guardó ninguna matrícula.</faultstring></SOAP-ENV:Fault></SOAP-ENV:Body></SOAP-ENV:Envelope>
```
