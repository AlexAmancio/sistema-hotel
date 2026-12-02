-- Hibernate crea esta tabla al iniciar (ddl-auto=update). Este script permite
-- aplicarla manualmente en instalaciones donde el esquema se gestione por SQL.
CREATE TABLE IF NOT EXISTS auditoria_evento (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    fecha DATETIME(6) NOT NULL,
    usuario VARCHAR(100) NOT NULL,
    ip VARCHAR(45),
    accion VARCHAR(30) NOT NULL,
    entidad VARCHAR(40) NOT NULL,
    entidad_id VARCHAR(100),
    antes VARCHAR(1000),
    despues VARCHAR(1000),
    motivo VARCHAR(300),
    INDEX idx_auditoria_fecha (fecha),
    INDEX idx_auditoria_usuario (usuario),
    INDEX idx_auditoria_entidad (entidad, entidad_id)
);
