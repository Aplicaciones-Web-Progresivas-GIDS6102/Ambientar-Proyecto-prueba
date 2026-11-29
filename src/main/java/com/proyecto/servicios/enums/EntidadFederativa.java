package com.proyecto.servicios.enums;

import java.util.Arrays;
import java.util.Optional;

/**
 * Entidades federativas con la clave de dos letras que RENAPO usa en las posiciones 12-13 de la CURP
 * (Instructivo Normativo para la Asignación de la CURP). NE = nacido en el extranjero.
 */
public enum EntidadFederativa {
    AS("Aguascalientes"),
    BC("Baja California"),
    BS("Baja California Sur"),
    CC("Campeche"),
    CL("Coahuila de Zaragoza"),
    CM("Colima"),
    CS("Chiapas"),
    CH("Chihuahua"),
    DF("Ciudad de México"),
    DG("Durango"),
    GT("Guanajuato"),
    GR("Guerrero"),
    HG("Hidalgo"),
    JC("Jalisco"),
    MC("México"),
    MN("Michoacán de Ocampo"),
    MS("Morelos"),
    NT("Nayarit"),
    NL("Nuevo León"),
    OC("Oaxaca"),
    PL("Puebla"),
    QT("Querétaro"),
    QR("Quintana Roo"),
    SP("San Luis Potosí"),
    SL("Sinaloa"),
    SR("Sonora"),
    TC("Tabasco"),
    TS("Tamaulipas"),
    TL("Tlaxcala"),
    VZ("Veracruz de Ignacio de la Llave"),
    YN("Yucatán"),
    ZS("Zacatecas"),
    NE("Nacido en el extranjero");

    private final String nombre;

    EntidadFederativa(String nombre) {
        this.nombre = nombre;
    }

    public String getNombre() {
        return nombre;
    }

    public static Optional<EntidadFederativa> desdeClave(String clave) {
        if (clave == null) {
            return Optional.empty();
        }
        String normalizada = clave.trim().toUpperCase();
        return Arrays.stream(values()).filter(e -> e.name().equals(normalizada)).findFirst();
    }
}
