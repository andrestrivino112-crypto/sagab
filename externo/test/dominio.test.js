import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { esCedulaValida } from '../src/domain/cedula.js';
import { crearEstudianteFicticio } from '../src/domain/estudiante.js';
import { GeneradorEstudiantes } from '../src/domain/GeneradorEstudiantes.js';
import { crearPlan } from '../src/domain/PlanEnvio.js';
import { CAMPOS_ESTUDIANTE, OPERACIONES } from '../src/domain/contrato.js';
import { construirSobre, leerRespuesta } from '../src/infrastructure/soap/SobreSoap.js';

const XSD = new URL('../../backend/src/main/resources/soap/matriculas.xsd', import.meta.url);

test('las cédulas generadas son válidas, distintas y únicas en 200 000 estudiantes', () => {
  const vistas = new Set();
  for (const n of [0, 1, 2_999_999, 3_000_000, 5_999_999]) {
    const e = crearEstudianteFicticio(n);
    assert.ok(esCedulaValida(e.estudianteCedula), e.estudianteCedula);
    assert.ok(esCedulaValida(e.representanteCedula), e.representanteCedula);
    assert.notEqual(e.estudianteCedula, e.representanteCedula);
  }
  for (let n = 3_000_000; n < 3_200_000; n++) vistas.add(crearEstudianteFicticio(n).estudianteCedula);
  assert.equal(vistas.size, 200_000);
});

test('el generador es determinista y perezoso', () => {
  assert.deepEqual(crearEstudianteFicticio(42), crearEstudianteFicticio(42));
  const lotes = new GeneradorEstudiantes().lotes(10, 4, 100);
  const tamanos = [...lotes].map((l) => l.estudiantes.length);
  assert.deepEqual(tamanos, [4, 4, 2]);
});

test('el orden de campos coincide con el xs:sequence de matriculas.xsd', () => {
  const xsd = readFileSync(XSD, 'utf-8');
  const tipo = /<xs:complexType name="estudiante">([\s\S]*?)<\/xs:complexType>/.exec(xsd)[1];
  const delXsd = [...tipo.matchAll(/<xs:element name="(\w+)"/g)].map((m) => m[1]);
  assert.deepEqual(CAMPOS_ESTUDIANTE, delXsd);
});

test('el sobre SOAP emite los campos en orden, escapa XML y omite opcionales vacíos', () => {
  const e = { ...crearEstudianteFicticio(7), direccion: 'Calle <A> & "B"', tipoSangre: '' };
  const xml = construirSobre(OPERACIONES.masiva, [e]);
  assert.match(xml, /<m:cargarMatriculasMasivasRequest><m:estudiante>/);
  assert.match(xml, /Calle &lt;A&gt; &amp; &quot;B&quot;/);
  assert.doesNotMatch(xml, /tipoSangre/);
  assert.equal(xml.match(/<m:documento>/g).length, 4);
  const orden = [...xml.matchAll(/<m:(\w+)>/g)].map((m) => m[1]).filter((n) => CAMPOS_ESTUDIANTE.includes(n));
  const esperado = CAMPOS_ESTUDIANTE.filter((c) => c !== 'tipoSangre' && !['institucionProcedencia', 'telefonoEstudiante', 'condicionMedica'].includes(c));
  assert.deepEqual([...new Set(orden)], esperado);
});

test('leerRespuesta distingue éxito y Fault', () => {
  assert.deepEqual(leerRespuesta('<a:total>5000</a:total>'), { total: 5000 });
  assert.deepEqual(leerRespuesta('<total xmlns="x">7</total>'), { total: 7 });
  assert.match(leerRespuesta('<faultstring xml:lang="es">Estudiante 3: cédula ya registrada</faultstring>').falla, /cédula ya registrada/);
});

test('el plan valida rangos y límite de lote por operación', () => {
  const base = { operacion: 'masiva', total: 200_000, tamanoLote: 5000, concurrencia: 2, inicio: 3_000_000 };
  assert.equal(crearPlan(base).lotes, 40);
  assert.throws(() => crearPlan({ ...base, operacion: 'matriculas' }), /tamaño de lote/);
  assert.throws(() => crearPlan({ ...base, inicio: 5_900_000 }), /no puede superar/);
  assert.throws(() => crearPlan({ ...base, total: 0 }), /total/);
  assert.throws(() => crearPlan({ ...base, operacion: 'otra' }), /desconocida/);
});
