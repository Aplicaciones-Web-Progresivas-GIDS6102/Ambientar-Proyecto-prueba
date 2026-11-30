package com.proyecto.servicios.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Entidad JPA que representa las credenciales y cuenta de Usuario en la tabla 'usuarios'.
 */
@Entity
@Table(name = "usuarios")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false, unique = true)
    @JsonIgnoreProperties({"usuario", "domicilio", "cuentas", "biometrias"})
    @ToString.Exclude
    private Cliente cliente;

    @Column(name = "username", nullable = false, unique = true, length = 50)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(name = "activo", nullable = false)
    private Boolean activo;

    @Column(name = "intentos_fallidos", nullable = false)
    private Integer intentosFallidos;

    @Column(name = "bloqueado", nullable = false)
    private Boolean bloqueado;

    @Column(name = "fecha_ultimo_acceso")
    private LocalDateTime fechaUltimoAcceso;

    /** Secreto TOTP (Base32) cifrado con AES. Nulo si nunca se configuró Google Authenticator. */
    @Column(name = "totp_secret", length = 255)
    @ToString.Exclude
    private String totpSecret;

    /** true únicamente cuando el usuario confirmó la vinculación con un código válido. */
    @Column(name = "totp_habilitado", nullable = false)
    @Builder.Default
    private Boolean totpHabilitado = false;

    /** Último intervalo TOTP (30 s) aceptado; evita reutilizar el mismo código. */
    @Column(name = "totp_ultimo_paso")
    private Long totpUltimoPaso;

    /** El usuario verificó su correo y recibe ahí un código de acceso en cada inicio de sesión (2FA por correo). */
    @Column(name = "correo_2fa_habilitado", nullable = false)
    @Builder.Default
    private Boolean correo2faHabilitado = false;

    @Column(name = "fecha_creacion", nullable = false, updatable = false)
    private LocalDateTime fechaCreacion;

    @Column(name = "fecha_actualizacion", nullable = false)
    private LocalDateTime fechaActualizacion;

    @OneToMany(mappedBy = "usuario", fetch = FetchType.LAZY)
    @JsonIgnoreProperties("usuario")
    @Builder.Default
    @ToString.Exclude
    private List<Sesion> sesiones = new ArrayList<>();

    @PrePersist
    void onCreate() {
        if (activo == null) activo = true;
        if (intentosFallidos == null) intentosFallidos = 0;
        if (bloqueado == null) bloqueado = false;
        if (totpHabilitado == null) totpHabilitado = false;
        fechaCreacion = LocalDateTime.now();
        fechaActualizacion = LocalDateTime.now();
    }

    @PreUpdate
    void onUpdate() {
        fechaActualizacion = LocalDateTime.now();
    }
}
