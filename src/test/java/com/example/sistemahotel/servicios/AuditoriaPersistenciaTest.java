package com.example.sistemahotel.servicios;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.example.sistemahotel.modelos.AuditoriaEvento;
import com.example.sistemahotel.modelos.Categoria;
import com.example.sistemahotel.repositories.IAuditoriaEventoRepository;

@Tag("integracion")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuditoriaPersistenciaTest {
    @Autowired private CategoriaService categorias;
    @Autowired private IAuditoriaEventoRepository eventos;
    @Autowired private MockMvc mockMvc;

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

    @Test
    @WithMockUser(username = "elon", roles = "ADMIN")
    void laVistaMuestraUnMovimientoRealYPermiteBuscarSuMotivo() throws Exception {
        eventos.save(new AuditoriaEvento(
            LocalDateTime.now(ZoneId.of("America/Lima")), "recepcion", "127.0.0.1",
            "ELIMINAR", "Consumo", "42", "Estadía #80 · Monto S/ 25", null, "cargo duplicado"));

        mockMvc.perform(get("/auditoria/").param("accion", "ELIMINAR").param("buscar", "duplicado"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Eliminó Consumo #42")))
            .andExpect(content().string(containsString("cargo duplicado")))
            .andExpect(content().string(containsString("Ver detalles")));
    }

    @Test
    @WithMockUser(username = "elon", roles = "ADMIN")
    void lasTarjetasAbrenElPeriodoMostradoYLaListaDeOperadores() throws Exception {
        LocalDate hoy = LocalDate.now(ZoneId.of("America/Lima"));
        LocalDate inicioSemana = hoy.minusDays(6);
        eventos.saveAll(List.of(
            new AuditoriaEvento(inicioSemana.atStartOfDay(), "operador-tarjetas", null,
                "ELIMINAR", "Consumo", "600", null, null,
                "[DEMO AUDITORÍA 2026-12-02] [LOTE AMPLIADO] Cargo duplicado de demostración"),
            new AuditoriaEvento(hoy.atStartOfDay(), "operador-tarjetas", null,
                "EDITAR", "Consumo", "601", null, null, null),
            new AuditoriaEvento(inicioSemana.minusDays(1).atTime(23, 59), "operador-antiguo", null,
                "ELIMINAR", "Consumo", "602", null, null, null),
            new AuditoriaEvento(hoy.plusDays(1).atStartOfDay(), "operador-futuro", null,
                "ELIMINAR", "Consumo", "603", null, null, null)
        ));

        mockMvc.perform(get("/auditoria/"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("href=\"/auditoria/?desde=" + hoy + "&amp;hasta=" + hoy + "#actividad\"")))
            .andExpect(content().string(containsString("href=\"/auditoria/?desde=" + inicioSemana + "&amp;hasta=" + hoy + "#actividad\"")))
            .andExpect(content().string(containsString("accion=ELIMINAR&amp;desde=" + inicioSemana + "&amp;hasta=" + hoy + "#actividad")))
            .andExpect(content().string(containsString("vista=operadores&amp;desde=" + inicioSemana + "&amp;hasta=" + hoy + "#operadores")));

        mockMvc.perform(get("/auditoria/").param("vista", "operadores")
                .param("desde", inicioSemana.toString()).param("hasta", hoy.toString()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Operadores en los últimos 7 días")))
            .andExpect(content().string(containsString("<strong>operador-tarjetas</strong>")))
            .andExpect(content().string(containsString("2 movimientos")))
            .andExpect(content().string(not(containsString("operador-antiguo"))))
            .andExpect(content().string(not(containsString("operador-futuro"))));

        mockMvc.perform(get("/auditoria/").param("accion", "ELIMINAR")
                .param("desde", inicioSemana.toString()).param("hasta", hoy.toString()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Eliminaciones de los últimos 7 días")))
            .andExpect(content().string(containsString("aria-current=\"true\"")))
            .andExpect(content().string(containsString("Acción: Eliminación")))
            .andExpect(content().string(containsString("value=\"CHECKOUT\">Check-out</option>")))
            .andExpect(content().string(containsString("Demostración</span>")))
            .andExpect(content().string(containsString("Cargo duplicado de demostración")))
            .andExpect(content().string(not(containsString("[LOTE AMPLIADO]"))));
    }

    @Test
    @WithMockUser(username = "elon", roles = "ADMIN")
    void elMotivoEnviadoAlEliminarQuedaEnElHistorial() throws Exception {
        Categoria categoria = new Categoria();
        categoria.setNombre("Auditoría motivo " + System.nanoTime());
        categoria.setPrecio(100);
        categorias.guardar(categoria);

        mockMvc.perform(post("/categorias/eliminar/" + categoria.getId() + "/")
                .with(csrf()).param("motivo", "Registro duplicado"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/categorias/"));

        assertTrue(eventos.findAll().stream()
            .anyMatch(e -> "ELIMINAR".equals(e.getAccion())
                && "Categoría".equals(e.getEntidad())
                && String.valueOf(categoria.getId()).equals(e.getEntidadId())
                && "Registro duplicado".equals(e.getMotivo())));
    }
}
