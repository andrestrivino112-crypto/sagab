<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!doctype html>
<html lang="es">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="referrer" content="no-referrer">
<title><c:out value="${empty hoja ? 'Evaluación escrita' : hoja.titulo()}"/></title>
<style>
  * { box-sizing: border-box }
  body { margin: 0 auto; max-width: 210mm; padding: 14mm; color: #172c3a; font: 11pt/1.5 system-ui, sans-serif; overflow-wrap: anywhere }
  header { border-bottom: 2px solid #274c62; padding-bottom: 10pt }
  header p, h1, h2 { margin: 0 }
  .institution { font-size: 10pt; font-weight: 650; letter-spacing: .06em; text-transform: uppercase }
  h1 { margin: 5pt 0; font: 700 23pt/1.18 Georgia, serif }
  .fields { display: flex; flex-wrap: wrap; gap: 10pt 18pt; margin: 16pt 0 }
  .field { display: flex; gap: 6pt; flex: 1; min-width: 12em }
  .line { flex: 1; border-bottom: 1px solid #667784 }
  .instructions, .prompt, .option { white-space: pre-wrap }
  article { margin: 16pt 0; break-inside: avoid }
  article h2 { font-size: 12pt }
  .section { font-size: 10pt; font-weight: 600 }
  small { font-weight: normal; white-space: nowrap }
  .ruled { height: 21pt; border-bottom: 1px solid #9aa6ae }
  .choices { list-style: none; padding: 0; margin: 6pt 0 }
  .choices li { margin-top: 4pt }
  .columns { display: flex; gap: 24pt }
  .columns ol { flex: 1; margin: 4pt 0; padding-left: 18pt }
  .formula { white-space: pre-wrap; font-family: monospace }
  img { display: block; max-width: 100%; max-height: 68mm; margin: 8pt 0; object-fit: contain }
  @page { size: A4; margin: 14mm }
  @media print { body { max-width: none; padding: 0; color: black } }
</style>
</head>
<body>
<header>
  <p class="institution"><c:out value="${institucion}"/></p>
  <h1><c:out value="${empty hoja ? 'Evaluación escrita' : hoja.titulo()}"/></h1>
  <c:if test="${not empty hoja}"><p><c:out value="${hoja.materia()}"/> · <c:out value="${hoja.curso()}"/> · <c:out value="${hoja.duracion()}"/> min · <c:out value="${hoja.puntos()}"/> puntos</p></c:if>
</header>
<div class="fields">
  <div class="field">Nombre y apellido <span class="line"></span></div>
  <div class="field">Fecha <span class="line"></span></div>
</div>
<c:if test="${empty hoja}">
  <div class="fields"><div class="field">Asignatura <span class="line"></span></div><div class="field">Curso <span class="line"></span></div></div>
</c:if>
<c:if test="${not empty hoja and not empty hoja.instrucciones()}"><p class="instructions"><c:out value="${hoja.instrucciones()}"/></p></c:if>
<c:choose>
  <c:when test="${empty hoja or empty hoja.preguntas()}">
    <c:forEach begin="1" end="3" var="numero"><article>
      <h2>Pregunta <c:out value="${numero}"/></h2>
      <c:forEach begin="1" end="5"><div class="ruled"></div></c:forEach>
    </article></c:forEach>
  </c:when>
  <c:otherwise>
    <c:forEach items="${hoja.preguntas()}" var="q" varStatus="fila">
      <article>
        <c:if test="${not empty q.seccion()}"><span class="section"><c:out value="${q.seccion()}"/></span></c:if>
        <h2><c:out value="${fila.count}"/>. <span class="prompt"><c:out value="${q.enunciado()}"/></span> <small>(<c:out value="${q.puntos()}"/> pt)</small></h2>
        <c:if test="${not empty q.formula()}"><p class="formula"><c:out value="${q.formula()}"/></p></c:if>
        <c:if test="${not empty q.idImagen()}"><img data-archivo="${q.idImagen()}" alt="Imagen de la pregunta ${fila.count}"></c:if>
        <c:choose>
          <c:when test="${q.tipo().name() eq 'RELACIONAR'}">
            <p>Escribe junto a cada elemento la letra que le corresponde.</p>
            <div class="columns"><ol><c:forEach items="${q.opciones()}" var="op"><li>_____ <c:out value="${op.texto()}"/></li></c:forEach></ol>
            <ol type="A"><c:forEach items="${q.columnaDerecha()}" var="op"><li><c:out value="${op.texto()}"/></li></c:forEach></ol></div>
          </c:when>
          <c:when test="${q.tipo().name() eq 'ORDENAR'}">
            <p>Numera los elementos en el orden correcto.</p>
            <ul class="choices"><c:forEach items="${q.opciones()}" var="op"><li>_____ <c:out value="${op.texto()}"/></li></c:forEach></ul>
          </c:when>
          <c:when test="${not empty q.opciones()}">
            <p><c:out value="${q.tipo().name() eq 'SELECCION_MULTIPLE' ? 'Marca las opciones que correspondan.' : 'Marca una opción.'}"/></p>
            <ul class="choices"><c:forEach items="${q.opciones()}" var="op"><li>□ <span class="option"><c:out value="${op.texto()}"/></span></li></c:forEach></ul>
          </c:when>
          <c:otherwise>
            <c:if test="${q.tipo().name() eq 'ARCHIVO'}"><p>Adjunta el trabajo e identifica las hojas entregadas.</p></c:if>
            <c:forEach begin="1" end="${q.tipo().name() eq 'RESPUESTA_LARGA' ? 6 : 3}"><div class="ruled"></div></c:forEach>
          </c:otherwise>
        </c:choose>
      </article>
    </c:forEach>
  </c:otherwise>
</c:choose>
<div class="fields"><div class="field">Calificación <span class="line"></span></div><div class="field">Firma docente <span class="line"></span></div></div>
</body>
</html>
