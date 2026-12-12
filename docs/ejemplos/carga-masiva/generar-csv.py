#!/usr/bin/env python3
"""Genera un CSV de matrículas con datos FICTICIOS.

Uso: python3 generar-csv.py [cantidad] [archivo.csv] [inicio]
  inicio: número desde el que se crean las cédulas; cámbielo para no repetir una carga anterior.
"""
import csv
import random
import sys

CABECERA = ("estudianteNombres,estudianteApellidos,estudianteCedula,fechaNacimiento,genero,nivel,seccion,"
            "anioLectivo,institucionProcedencia,direccion,telefonoEstudiante,tipoSangre,condicionMedica,"
            "representanteNombres,representanteApellidos,representanteCedula,parentesco,representanteEmail,"
            "representanteTelefono,contactoEmergencia,documentos").split(",")
NOMBRES = ["Alfa", "Beta", "Gama", "Delta", "Sigma", "Omega", "Kappa", "Lambda"]
APELLIDOS = ["Ficticio", "Prueba", "Ensayo", "Muestra", "Ejemplo", "Simulado"]


def cedula(base):
    """Agrega el dígito verificador (módulo 10) a nueve dígitos."""
    suma = 0
    for i, digito in enumerate(map(int, base)):
        valor = digito * (2 if i % 2 == 0 else 1)
        suma += valor - 9 if valor >= 10 else valor
    return base + str((10 - suma % 10) % 10)


def main():
    cantidad = int(sys.argv[1]) if len(sys.argv) > 1 else 100_000
    archivo = sys.argv[2] if len(sys.argv) > 2 else "matriculas-masivas.csv"
    inicio = int(sys.argv[3]) if len(sys.argv) > 3 else 1_000_000
    if cantidad < 1 or inicio < 0 or inicio + cantidad > 7_000_000:
        sys.exit("Use inicio >= 0 y inicio + cantidad <= 7000000.")
    with open(archivo, "w", newline="", encoding="utf-8") as salida:
        escritor = csv.writer(salida, lineterminator="\n")
        escritor.writerow(CABECERA)
        escritor.writerows(filas(cantidad, inicio))
    print(f"{cantidad} estudiantes ficticios en {archivo}")


def filas(cantidad, inicio):
    """Filas ficticias en el orden de CABECERA."""
    azar = random.Random(inicio)
    for n in range(inicio, inicio + cantidad):
        apellidos = f"{azar.choice(APELLIDOS)} {azar.choice(APELLIDOS)}"
        telefono = f"09{n:08d}"
        yield [
            f"{azar.choice(NOMBRES)} {azar.choice(NOMBRES)}", apellidos, cedula(f"17{n:07d}"),
            f"{azar.randint(2008, 2011)}-{azar.randint(1, 12):02d}-{azar.randint(1, 28):02d}",
            azar.choice("MF"), f"{azar.randint(1, 3)}° BGU", azar.choice("AB"), "2025-2026",
            "", f"Calle Ficticia {n}", "", azar.choice(["O+", "A+", "B+", ""]), "",
            "Representante Demo", apellidos, cedula(f"09{n:07d}"), azar.choice(["Padre", "Madre"]),
            f"representante{n}@example.com", telefono, f"Contacto Demo {telefono}",
            "cedula_est|partida|foto|conducta"]


if __name__ == "__main__":
    main()
