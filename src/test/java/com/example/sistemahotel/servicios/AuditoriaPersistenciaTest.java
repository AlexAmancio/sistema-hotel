package com.example.sistemahotel.servicios;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import com.example.sistemahotel.modelos.AuditoriaEvento;
import com.example.sistemahotel.modelos.Categoria;
import com.example.sistemahotel.repositories.IAuditoriaEventoRepository;

@Tag("integracion")
@SpringBootTest
@Transactional
class AuditoriaPersistenciaTest {
    @Autowired private CategoriaService categorias;
    @Autowired private IAuditoriaEventoRepository eventos;

    @Test
    void crearYEliminarQuedanRegistradosEnLaMismaTransaccion() {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken("auditor-prueba", "", List.of()));
        try {
            Categoria categoria = new Categoria();
            categoria.setNombre("Prueba auditoría " + System.nanoTime());
            categoria.setPrecio(100);
            categorias.guardar(categoria);
            categorias.eliminar(categoria.getId());

            List<AuditoriaEvento> historial = eventos.findAll().stream()
                .filter(e -> "Categoría".equals(e.getEntidad()))
                .filter(e -> String.valueOf(categoria.getId()).equals(e.getEntidadId()))
                .filter(e -> "auditor-prueba".equals(e.getUsuario()))
                .toList();
            assertEquals(2, historial.size());
            assertTrue(historial.stream().anyMatch(e -> "CREAR".equals(e.getAccion())));
            assertTrue(historial.stream().anyMatch(e -> "ELIMINAR".equals(e.getAccion()) && e.getAntes() != null));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
