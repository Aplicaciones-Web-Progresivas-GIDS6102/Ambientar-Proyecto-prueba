package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.dto.ClavesIdentidadRequestDTO;
import com.proyecto.servicios.dto.ClavesIdentidadResponseDTO;
import com.proyecto.servicios.enums.EntidadFederativa;
import com.proyecto.servicios.exception.ValidacionNegocioException;
import com.proyecto.servicios.service.ClaveIdentidadService;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Cálculo de CURP y RFC (persona física) a partir de los datos personales.
 * <ul>
 *   <li>CURP: reglas del Instructivo Normativo para la Asignación de la CURP (RENAPO). Las posiciones 1-16
 *   se derivan de los datos; la posición 17 (homonimia) la asigna RENAPO, aquí se usa el valor por defecto
 *   ('0' para nacidos antes de 2000, 'A' a partir de 2000) y la 18 es el dígito verificador.</li>
 *   <li>RFC: algoritmo del SAT (raíz de 10 posiciones, homoclave de 2 caracteres y dígito verificador).</li>
 * </ul>
 * Las claves resultantes son CALCULADAS, nunca oficiales: no existe acceso a un servicio de RENAPO o del SAT.
 */
@Service
public class ClaveIdentidadServiceImpl implements ClaveIdentidadService {

    static final String ADVERTENCIA = "Claves calculadas por algoritmo con los datos capturados. "
            + "No han sido validadas por RENAPO ni por el SAT; la homoclave oficial puede ser distinta.";

    private static final String DICCIONARIO_CURP = "0123456789ABCDEFGHIJKLMNÑOPQRSTUVWXYZ";
    private static final String DICCIONARIO_RFC = "0123456789ABCDEFGHIJKLMN&OPQRSTUVWXYZ Ñ";
    private static final String TABLA_HOMOCLAVE = "123456789ABCDEFGHIJKLMNPQRSTUVWXYZ";
    private static final String VOCALES = "AEIOU";
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("yyMMdd");

    private static final Set<String> PARTICULAS = Set.of(
            "DA", "DAS", "DE", "DEL", "DER", "DI", "DIE", "DD", "EL", "LA", "LOS", "LAS", "LE", "LES",
            "MAC", "MC", "VAN", "VON", "Y");
    private static final Set<String> NOMBRES_COMUNES = Set.of("MARIA", "MA", "JOSE", "J");

    private static final Set<String> ALTISONANTES_CURP = Set.of(
            "BACA", "BAKA", "BUEI", "BUEY", "CACA", "CACO", "CAGA", "CAGO", "CAKA", "CAKO", "COGE", "COGI",
            "COJA", "COJE", "COJI", "COJO", "COLA", "CULO", "FALO", "FETO", "GETA", "GUEI", "GUEY", "JETA",
            "JOTO", "KACA", "KACO", "KAGA", "KAGO", "KAKA", "KAKO", "KOGE", "KOGI", "KOJA", "KOJE", "KOJI",
            "KOJO", "KOLA", "KULO", "LILO", "LOCA", "LOCO", "LOKA", "LOKO", "MAME", "MAMO", "MEAR", "MEAS",
            "MEON", "MIAR", "MION", "MOCO", "MOKO", "MULA", "MULO", "NACA", "NACO", "PEDA", "PEDO", "PENE",
            "PIPI", "PITO", "POPO", "PUTA", "PUTO", "QULO", "RATA", "ROBA", "ROBE", "ROBO", "RUIN", "SENO",
            "TETA", "VACA", "VAGA", "VAGO", "VAKA", "VUEI", "VUEY", "WUEI", "WUEY");

    private static final Set<String> ALTISONANTES_RFC = Set.of(
            "BUEI", "BUEY", "CACA", "CACO", "CAGA", "CAGO", "CAKA", "CAKO", "COGE", "COJA", "COJE", "COJI",
            "COJO", "CULO", "FETO", "GUEY", "JOTO", "KACA", "KACO", "KAGA", "KAGO", "KOGE", "KOJO", "KAKA",
            "KULO", "MAME", "MAMO", "MEAR", "MEAS", "MEON", "MION", "MOCO", "MULA", "PEDA", "PEDO", "PENE",
            "PUTA", "PUTO", "QULO", "RATA", "RUIN");

    @Override
    public ClavesIdentidadResponseDTO calcular(ClavesIdentidadRequestDTO datos) {
        return ClavesIdentidadResponseDTO.builder()
                .curp(calcularCurp(datos))
                .rfc(calcularRfc(datos))
                .origen(ClavesIdentidadResponseDTO.ORIGEN_CALCULADA)
                .validadaOficialmente(false)
                .advertencia(ADVERTENCIA)
                .build();
    }

    @Override
    public String calcularCurp(ClavesIdentidadRequestDTO datos) {
        validarDatosMinimos(datos);
        String paterno = sinParticulas(normalizar(datos.getApellidoPaterno()));
        String materno = sinParticulas(normalizar(datos.getApellidoMaterno()));
        String nombre = nombreParaClave(datos);

        StringBuilder raiz = new StringBuilder()
                .append(letraCurp(paterno.charAt(0)))
                .append(primeraVocalInterna(paterno))
                .append(materno.isEmpty() ? 'X' : letraCurp(materno.charAt(0)))
                .append(letraCurp(nombre.charAt(0)));
        if (ALTISONANTES_CURP.contains(raiz.toString())) {
            raiz.setCharAt(1, 'X');
        }

        String sexo = sexoCurp(datos.getSexo());
        String entidad = EntidadFederativa.desdeClave(datos.getEntidadNacimiento())
                .orElseThrow(() -> new ValidacionNegocioException("La entidad de nacimiento no es válida."))
                .name();

        LocalDate fecha = datos.getFechaNacimiento();
        String curp17 = raiz
                + fecha.format(FECHA)
                + sexo
                + entidad
                + primeraConsonanteInterna(paterno)
                + (materno.isEmpty() ? 'X' : primeraConsonanteInterna(materno))
                + primeraConsonanteInterna(nombre)
                + (fecha.getYear() < 2000 ? '0' : 'A');
        return curp17 + digitoVerificadorCurp(curp17);
    }

    @Override
    public String calcularRfc(ClavesIdentidadRequestDTO datos) {
        validarDatosMinimos(datos);
        String paterno = sinParticulas(normalizar(datos.getApellidoPaterno()));
        String materno = sinParticulas(normalizar(datos.getApellidoMaterno()));
        String nombre = nombreParaClave(datos);

        String letras;
        if (materno.isEmpty()) {
            letras = primeras(paterno, 2) + primeras(nombre, 2);
        } else if (paterno.length() <= 2) {
            letras = "" + paterno.charAt(0) + materno.charAt(0) + primeras(nombre, 2);
        } else {
            letras = "" + paterno.charAt(0) + primeraVocalInterna(paterno) + materno.charAt(0) + nombre.charAt(0);
        }
        if (ALTISONANTES_RFC.contains(letras)) {
            letras = letras.substring(0, 3) + "X";
        }

        String raiz = letras + datos.getFechaNacimiento().format(FECHA);
        String nombreCompleto = String.join(" ",
                normalizar(datos.getApellidoPaterno()),
                normalizar(datos.getApellidoMaterno()),
                normalizar(nombreCompletoDado(datos))).trim();
        String conHomoclave = raiz + homoclave(nombreCompleto);
        return conHomoclave + digitoVerificadorRfc(conHomoclave);
    }

    @Override
    public void validarCoherencia(String curp, String rfc, ClavesIdentidadRequestDTO datos) {
        String curpNormalizada = curp == null ? "" : curp.trim().toUpperCase(Locale.ROOT);
        String rfcNormalizado = rfc == null ? "" : rfc.trim().toUpperCase(Locale.ROOT);

        String curpEsperada = calcularCurp(datos);
        if (curpNormalizada.length() != 18 || !curpNormalizada.startsWith(curpEsperada.substring(0, 16))) {
            throw new ValidacionNegocioException(
                    "La CURP no corresponde al nombre, fecha de nacimiento, sexo y entidad de nacimiento capturados.");
        }
        if (digitoVerificadorCurp(curpNormalizada.substring(0, 17)) != curpNormalizada.charAt(17)) {
            throw new ValidacionNegocioException("El dígito verificador de la CURP es incorrecto.");
        }

        String rfcEsperado = calcularRfc(datos);
        if (rfcNormalizado.length() != 13 || !rfcNormalizado.startsWith(rfcEsperado.substring(0, 10))) {
            throw new ValidacionNegocioException(
                    "El RFC no corresponde al nombre y fecha de nacimiento capturados.");
        }
        if (digitoVerificadorRfc(rfcNormalizado.substring(0, 12)) != rfcNormalizado.charAt(12)) {
            throw new ValidacionNegocioException("El dígito verificador del RFC es incorrecto.");
        }
    }

    // ───────────────── Utilidades del algoritmo ─────────────────

    static char digitoVerificadorCurp(String curp17) {
        int suma = 0;
        for (int i = 0; i < 17; i++) {
            int valor = DICCIONARIO_CURP.indexOf(curp17.charAt(i));
            if (valor < 0) {
                throw new ValidacionNegocioException("La CURP contiene caracteres no válidos.");
            }
            suma += valor * (18 - i);
        }
        int digito = 10 - (suma % 10);
        return (char) ('0' + (digito == 10 ? 0 : digito));
    }

    static char digitoVerificadorRfc(String rfc12) {
        int suma = 0;
        for (int i = 0; i < 12; i++) {
            int valor = DICCIONARIO_RFC.indexOf(rfc12.charAt(i));
            if (valor < 0) {
                throw new ValidacionNegocioException("El RFC contiene caracteres no válidos.");
            }
            suma += valor * (13 - i);
        }
        int residuo = suma % 11;
        if (residuo == 0) {
            return '0';
        }
        int digito = 11 - residuo;
        return digito == 10 ? 'A' : (char) ('0' + digito);
    }

    static String homoclave(String nombreCompleto) {
        StringBuilder numeros = new StringBuilder("0");
        for (char c : nombreCompleto.toCharArray()) {
            numeros.append(valorHomoclave(c));
        }
        int suma = 0;
        for (int i = 0; i < numeros.length() - 1; i++) {
            int par = Integer.parseInt(numeros.substring(i, i + 2));
            int digito = numeros.charAt(i + 1) - '0';
            suma += par * digito;
        }
        int ultimos = suma % 1000;
        return "" + TABLA_HOMOCLAVE.charAt(ultimos / 34) + TABLA_HOMOCLAVE.charAt(ultimos % 34);
    }

    private static String valorHomoclave(char c) {
        if (c == ' ') return "00";
        if (Character.isDigit(c)) return "0" + c;
        if (c == '&' || c == 'Ñ') return "10";
        if (c >= 'A' && c <= 'I') return String.valueOf(11 + (c - 'A'));
        if (c >= 'J' && c <= 'R') return String.valueOf(21 + (c - 'J'));
        if (c >= 'S' && c <= 'Z') return String.valueOf(32 + (c - 'S'));
        return "00";
    }

    /** Mayúsculas, sin acentos (conserva Ñ), solo letras y espacios simples. */
    static String normalizar(String valor) {
        if (valor == null) {
            return "";
        }
        String mayus = valor.trim().toUpperCase(Locale.ROOT).replace('Ñ', '\u0001');
        String sinAcentos = Normalizer.normalize(mayus, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sinAcentos.replace('\u0001', 'Ñ')
                .replaceAll("[^A-ZÑ ]", "")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static String sinParticulas(String valor) {
        List<String> palabras = new ArrayList<>(Arrays.asList(valor.split(" ")));
        List<String> filtradas = palabras.stream().filter(p -> !p.isEmpty() && !PARTICULAS.contains(p)).toList();
        return filtradas.isEmpty() ? valor : String.join(" ", filtradas);
    }

    private static String nombreCompletoDado(ClavesIdentidadRequestDTO datos) {
        String segundo = datos.getSegundoNombre();
        return (segundo == null || segundo.isBlank()) ? datos.getNombre() : datos.getNombre() + " " + segundo;
    }

    /** Nombre que se usa en la clave: si es compuesto y el primero es MARÍA o JOSÉ, se toma el siguiente. */
    private static String nombreParaClave(ClavesIdentidadRequestDTO datos) {
        String completo = sinParticulas(normalizar(nombreCompletoDado(datos)));
        String[] palabras = completo.split(" ");
        if (palabras.length > 1 && NOMBRES_COMUNES.contains(palabras[0])) {
            return String.join(" ", Arrays.copyOfRange(palabras, 1, palabras.length));
        }
        return completo;
    }

    private static char letraCurp(char c) {
        return c == 'Ñ' ? 'X' : c;
    }

    private static char primeraVocalInterna(String palabra) {
        for (int i = 1; i < palabra.length(); i++) {
            if (VOCALES.indexOf(palabra.charAt(i)) >= 0) {
                return palabra.charAt(i);
            }
        }
        return 'X';
    }

    private static char primeraConsonanteInterna(String palabra) {
        for (int i = 1; i < palabra.length(); i++) {
            char c = palabra.charAt(i);
            if (c != ' ' && VOCALES.indexOf(c) < 0) {
                return letraCurp(c);
            }
        }
        return 'X';
    }

    private static String primeras(String palabra, int n) {
        String sinEspacios = palabra.replace(" ", "");
        return (sinEspacios + "XX").substring(0, n);
    }

    private static String sexoCurp(String sexo) {
        String s = sexo == null ? "" : sexo.trim().toUpperCase(Locale.ROOT);
        return switch (s) {
            case "M", "H", "HOMBRE", "MASCULINO" -> "H";
            case "F", "MUJER", "FEMENINO" -> "M";
            case "X" -> "X";
            default -> throw new ValidacionNegocioException("El sexo es inválido. Debe ser M, F o X.");
        };
    }

    private static void validarDatosMinimos(ClavesIdentidadRequestDTO datos) {
        if (datos == null || normalizar(datos.getNombre()).isEmpty()
                || normalizar(datos.getApellidoPaterno()).isEmpty()
                || datos.getFechaNacimiento() == null) {
            throw new ValidacionNegocioException(
                    "Para calcular la CURP y el RFC se requieren nombre, apellidos, fecha de nacimiento, sexo y entidad de nacimiento válidos.");
        }
    }
}
