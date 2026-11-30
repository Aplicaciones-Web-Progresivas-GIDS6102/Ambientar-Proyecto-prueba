package com.proyecto.servicios.security;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Política de contraseñas de GESTO PAGO. Es la autoridad final: el Frontend y la app móvil muestran las mismas
 * reglas, pero solo esta clase decide si una contraseña se acepta al crear un usuario.
 *
 * <ul>
 *   <li>Entre 8 y 100 caracteres (se recomiendan 12 o más).</li>
 *   <li>Al menos una mayúscula, una minúscula, un número y un carácter especial.</li>
 *   <li>Sin espacios al inicio ni al final.</li>
 *   <li>No puede ser una contraseña común o fácil de adivinar (p. ej. «Password123!», «Qwerty123$»,
 *       «Contraseña1!»), ni contener el nombre de usuario o la parte local del correo.</li>
 * </ul>
 */
public final class PoliticaContrasena {

    public static final int LONGITUD_MINIMA = 8;
    public static final int LONGITUD_RECOMENDADA = 12;
    public static final int LONGITUD_MAXIMA = 100;

    public static final String REQ_LONGITUD = "Debe tener al menos " + LONGITUD_MINIMA + " caracteres.";
    public static final String REQ_LONGITUD_MAXIMA = "No debe superar " + LONGITUD_MAXIMA + " caracteres.";
    public static final String REQ_MAYUSCULA = "Debe incluir al menos una letra mayúscula.";
    public static final String REQ_MINUSCULA = "Debe incluir al menos una letra minúscula.";
    public static final String REQ_NUMERO = "Debe incluir al menos un número.";
    public static final String REQ_ESPECIAL = "Debe incluir al menos un carácter especial (por ejemplo ! @ # $ % & * ?).";
    public static final String REQ_ESPACIOS = "No debe iniciar ni terminar con espacios.";
    public static final String REQ_COMUN = "Es una contraseña común o fácil de adivinar; elige una menos predecible.";
    public static final String REQ_DATOS_PERSONALES = "No debe contener tu nombre de usuario ni tu correo.";

    /**
     * Palabras base de contraseñas comunes (en minúsculas, sin acentos, solo letras). Una contraseña se rechaza si,
     * al quitarle números y símbolos, queda exactamente una de estas palabras (p. ej. «Password2024!» → «password»).
     */
    private static final Set<String> PALABRAS_COMUNES = Set.of(
            "password", "passw", "pass", "passwd", "contrasena", "contrasenia", "clave", "secreto", "secret",
            "qwerty", "qwertyuiop", "asdf", "asdfgh", "asdfghjkl", "zxcvbn", "zxcvbnm", "qwertz", "azerty",
            "abc", "abcd", "abcde", "abcdef", "abcdefg", "abcdefgh", "abcdefghi",
            "admin", "administrador", "administrator", "root", "usuario", "user", "login", "welcome", "bienvenido",
            "hola", "holamundo", "iloveyou", "teamo", "teamomucho", "amor", "amorcito", "princesa", "princess",
            "dragon", "monkey", "master", "shadow", "sunshine", "football", "futbol", "baseball", "superman",
            "batman", "pokemon", "letmein", "trustno", "starwars", "whatever", "freedom", "michael", "jordan",
            "mexico", "america", "chivas", "guadalajara", "monterrey", "banco", "gestopago", "gestopagos",
            "cambiar", "changeme", "default", "test", "prueba", "pruebas", "demo", "temporal", "nueva");

    /** Secuencias de teclado o alfabéticas/numéricas que hacen una contraseña predecible. */
    private static final List<String> SECUENCIAS = List.of(
            "0123456789", "9876543210", "abcdefghijklmnopqrstuvwxyz", "zyxwvutsrqponmlkjihgfedcba",
            "qwertyuiop", "asdfghjkl", "zxcvbnm", "poiuytrewq", "lkjhgfdsa", "mnbvcxz");

    private PoliticaContrasena() {
    }

    /** Requisitos que la contraseña no cumple, sin datos de contexto. Lista vacía = válida. */
    public static List<String> incumplimientos(String password) {
        return incumplimientos(password, List.of());
    }

    /**
     * Requisitos que la contraseña no cumple.
     *
     * @param datosPersonales nombre de usuario, correo, nombre, etc. que la contraseña no debe contener
     */
    public static List<String> incumplimientos(String password, List<String> datosPersonales) {
        List<String> faltantes = new ArrayList<>();
        String valor = password == null ? "" : password;

        if (valor.length() < LONGITUD_MINIMA) {
            faltantes.add(REQ_LONGITUD);
        }
        if (valor.length() > LONGITUD_MAXIMA) {
            faltantes.add(REQ_LONGITUD_MAXIMA);
        }
        if (valor.codePoints().noneMatch(Character::isUpperCase)) {
            faltantes.add(REQ_MAYUSCULA);
        }
        if (valor.codePoints().noneMatch(Character::isLowerCase)) {
            faltantes.add(REQ_MINUSCULA);
        }
        if (valor.codePoints().noneMatch(Character::isDigit)) {
            faltantes.add(REQ_NUMERO);
        }
        if (valor.codePoints().allMatch(c -> Character.isLetterOrDigit(c) || Character.isWhitespace(c))) {
            faltantes.add(REQ_ESPECIAL);
        }
        if (!valor.isEmpty() && (Character.isWhitespace(valor.charAt(0))
                || Character.isWhitespace(valor.charAt(valor.length() - 1)))) {
            faltantes.add(REQ_ESPACIOS);
        }
        if (!valor.isEmpty() && esPredecible(valor)) {
            faltantes.add(REQ_COMUN);
        }
        if (!valor.isEmpty() && contieneDatosPersonales(valor, datosPersonales)) {
            faltantes.add(REQ_DATOS_PERSONALES);
        }
        return faltantes;
    }

    public static boolean esValida(String password) {
        return incumplimientos(password).isEmpty();
    }

    /** Mensaje único para la respuesta de error con todos los requisitos que faltan. */
    public static String mensaje(List<String> faltantes) {
        return "La contraseña no cumple la política de seguridad: " + String.join(" ", faltantes);
    }

    /** Caracteres «propios» mínimos que debe aportar una contraseña además de palabras comunes y secuencias. */
    private static final int MINIMO_CARACTERES_PROPIOS = 4;

    /**
     * Predecible si: su parte alfabética es una palabra común (también con sustituciones como p@ssw0rd); es casi un
     * solo carácter repetido; o, quitando palabras comunes y secuencias (abc, 123, qwerty…), le quedan menos de
     * {@value #MINIMO_CARACTERES_PROPIOS} caracteres propios (p. ej. «12345678Aa!», «Qwerty1234!x»).
     */
    static boolean esPredecible(String password) {
        String normal = normalizar(password);
        String letras = normal.replaceAll("[^a-z]", "");
        String alfanumerico = normal.replaceAll("[^a-z0-9]", "");

        if (letras.isEmpty() || PALABRAS_COMUNES.contains(letras)) {
            return true;
        }
        if (alfanumerico.chars().distinct().count() <= 2) {
            return true;
        }
        // Palabras comunes con sustituciones típicas (P@ssw0rd123 → password): se quitan números/símbolos finales
        String nucleo = normal.replaceAll("[^a-z]+$", "").replaceAll("^[^a-z]+", "");
        String desleet = nucleo.replace('@', 'a').replace('4', 'a').replace('3', 'e').replace('1', 'i')
                .replace('!', 'i').replace('0', 'o').replace('$', 's').replace('5', 's').replace('7', 't')
                .replaceAll("[^a-z]", "");
        if (PALABRAS_COMUNES.contains(desleet)) {
            return true;
        }
        return caracteresPropios(alfanumerico) < MINIMO_CARACTERES_PROPIOS;
    }

    /**
     * Mínimo de caracteres que no forman parte de una secuencia (≥3) ni de una palabra común (≥4).
     * Programación dinámica: tiempo acotado aun con entradas maliciosas.
     */
    private static int caracteresPropios(String texto) {
        int n = texto.length();
        int[] costo = new int[n + 1]; // costo[i]: mínimo para texto[i..]
        for (int i = n - 1; i >= 0; i--) {
            costo[i] = 1 + costo[i + 1];
            for (int fin = i + 3; fin <= n; fin++) {
                String tramo = texto.substring(i, fin);
                if (costo[fin] < costo[i] && (esTramoDeSecuencia(tramo)
                        || (tramo.length() >= 4 && PALABRAS_COMUNES.contains(tramo)))) {
                    costo[i] = costo[fin];
                }
            }
        }
        return costo[0];
    }

    private static boolean esTramoDeSecuencia(String tramo) {
        for (String secuencia : SECUENCIAS) {
            if (secuencia.contains(tramo)) {
                return true;
            }
        }
        return false;
    }

    private static boolean contieneDatosPersonales(String password, List<String> datosPersonales) {
        if (datosPersonales == null) {
            return false;
        }
        String normal = normalizar(password);
        for (String dato : datosPersonales) {
            if (dato == null) {
                continue;
            }
            String base = normalizar(dato.contains("@") ? dato.substring(0, dato.indexOf('@')) : dato)
                    .replaceAll("[^a-z0-9]", "");
            if (base.length() >= 4 && normal.replaceAll("[^a-z0-9]", "").contains(base)) {
                return true;
            }
        }
        return false;
    }

    private static String normalizar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}
