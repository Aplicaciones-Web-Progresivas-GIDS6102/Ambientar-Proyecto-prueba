package com.proyecto.servicios.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Código de un solo uso enviado por correo como segundo factor (tabla 'codigos_2fa').
 * Solo se guarda el hash BCrypt del código.
 */
@Entity
@Table(name = "codigos_2fa")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CodigoDosFactores {

    public enum Proposito { LOGIN, CONFIGURACION, GESTION }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @Column(name = "codigo_hash", nullable = false, length = 100)
    @ToString.Exclude
    private String codigoHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "proposito", nullable = false, length = 20)
    private Proposito proposito;

    @Column(name = "intentos", nullable = false)
    @Builder.Default
    private Integer intentos = 0;

    @Column(name = "consumido", nullable = false)
    @Builder.Default
    private Boolean consumido = false;

    @Column(name = "fecha_expiracion", nullable = false)
    private LocalDateTime fechaExpiracion;

    @Column(name = "fecha_creacion", nullable = false, updatable = false)
    private LocalDateTime fechaCreacion;

    @PrePersist
    void onCreate() {
        if (fechaCreacion == null) {
            fechaCreacion = LocalDateTime.now();
        }
    }
}
