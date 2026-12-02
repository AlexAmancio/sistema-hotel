package com.example.sistemahotel.modelos;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

@Entity
@Table(name = "auditoria_evento", indexes = {
    @Index(name = "idx_auditoria_fecha", columnList = "fecha"),
    @Index(name = "idx_auditoria_usuario", columnList = "usuario"),
    @Index(name = "idx_auditoria_entidad", columnList = "entidad, entidad_id")
})
public class AuditoriaEvento {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private LocalDateTime fecha;

    @Column(nullable = false, length = 100, updatable = false)
    private String usuario;

    @Column(length = 45, updatable = false)
    private String ip;

    @Column(nullable = false, length = 30, updatable = false)
    private String accion;

    @Column(nullable = false, length = 40, updatable = false)
    private String entidad;

    @Column(name = "entidad_id", length = 100, updatable = false)
    private String entidadId;

    @Column(length = 1000, updatable = false)
    private String antes;

    @Column(length = 1000, updatable = false)
    private String despues;

    @Column(length = 300, updatable = false)
    private String motivo;

    protected AuditoriaEvento() {}

    public AuditoriaEvento(LocalDateTime fecha, String usuario, String ip, String accion,
            String entidad, String entidadId, String antes, String despues, String motivo) {
        this.fecha = fecha;
        this.usuario = usuario;
        this.ip = ip;
        this.accion = accion;
        this.entidad = entidad;
        this.entidadId = entidadId;
        this.antes = antes;
        this.despues = despues;
        this.motivo = motivo;
    }

    public Long getId() { return id; }
    public LocalDateTime getFecha() { return fecha; }
    public String getUsuario() { return usuario; }
    public String getIp() { return ip; }
    public String getAccion() { return accion; }
    public String getEntidad() { return entidad; }
    public String getEntidadId() { return entidadId; }
    public String getAntes() { return antes; }
    public String getDespues() { return despues; }
    public String getMotivo() { return motivo; }
}
