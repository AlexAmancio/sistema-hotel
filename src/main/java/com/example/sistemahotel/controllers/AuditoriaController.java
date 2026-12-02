package com.example.sistemahotel.controllers;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.example.sistemahotel.modelos.AuditoriaEvento;
import com.example.sistemahotel.repositories.IAuditoriaEventoRepository;

@Controller
@RequestMapping("/auditoria/")
public class AuditoriaController {
    private final IAuditoriaEventoRepository eventos;

    public AuditoriaController(IAuditoriaEventoRepository eventos) {
        this.eventos = eventos;
    }

    @GetMapping
    public String listar(@RequestParam(defaultValue = "0") int page,
            @RequestParam(required = false) String usuario,
            @RequestParam(required = false) String accion,
            @RequestParam(required = false) String entidad,
            @RequestParam(required = false) String registro,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            Model model) {
        String usuarioFiltro = limpio(usuario);
        String accionFiltro = limpio(accion);
        String entidadFiltro = limpio(entidad);
        String registroFiltro = limpio(registro);
        Specification<AuditoriaEvento> filtro = (root, query, cb) -> cb.conjunction();
        if (usuarioFiltro != null) {
            filtro = filtro.and((root, query, cb) -> cb.like(cb.lower(root.get("usuario")), "%" + usuarioFiltro.toLowerCase() + "%"));
        }
        if (accionFiltro != null) {
            filtro = filtro.and((root, query, cb) -> cb.equal(root.get("accion"), accionFiltro));
        }
        if (entidadFiltro != null) {
            filtro = filtro.and((root, query, cb) -> cb.equal(root.get("entidad"), entidadFiltro));
        }
        if (registroFiltro != null) {
            filtro = filtro.and((root, query, cb) -> cb.equal(root.get("entidadId"), registroFiltro));
        }
        if (desde != null) {
            filtro = filtro.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("fecha"), desde.atStartOfDay()));
        }
        if (hasta != null) {
            filtro = filtro.and((root, query, cb) -> cb.lessThan(root.get("fecha"), hasta.plusDays(1).atStartOfDay()));
        }
        Page<AuditoriaEvento> resultado = eventos.findAll(filtro,
            PageRequest.of(Math.max(0, page), 20, Sort.by(Sort.Direction.DESC, "fecha", "id")));
        model.addAttribute("eventos", resultado);
        model.addAttribute("usuario", usuarioFiltro);
        model.addAttribute("accion", accionFiltro);
        model.addAttribute("entidad", entidadFiltro);
        model.addAttribute("registro", registroFiltro);
        model.addAttribute("desde", desde);
        model.addAttribute("hasta", hasta);
        model.addAttribute("acciones", List.of("CREAR", "EDITAR", "ELIMINAR", "CHECKOUT", "CANCELAR", "NO_SHOW", "EXTENDER", "EMITIR"));
        model.addAttribute("entidades", List.of("Estadía", "Consumo", "Habitación", "Cliente", "Categoría", "Producto", "Usuario", "Reserva", "Comprobante"));
        return "auditoria/lista";
    }

    private static String limpio(String valor) {
        if (valor == null || valor.isBlank()) return null;
        String limpio = valor.trim();
        return limpio.length() > 100 ? limpio.substring(0, 100) : limpio;
    }
}
