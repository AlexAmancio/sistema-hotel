package com.example.sistemahotel.controllers;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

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
import com.example.sistemahotel.repositories.IAuditoriaEventoRepository.ActividadOperador;

@Controller
@RequestMapping("/auditoria/")
public class AuditoriaController {
    private static final ZoneId ZONA_HOTEL = ZoneId.of("America/Lima");
    private static final Map<String, String> ACCIONES_VISIBLES = Map.ofEntries(
        Map.entry("CREAR", "Creó"), Map.entry("EDITAR", "Editó"),
        Map.entry("ELIMINAR", "Eliminó"), Map.entry("CHECKOUT", "Hizo check-out de"),
        Map.entry("CANCELAR", "Canceló"), Map.entry("NO_SHOW", "Marcó no-show en"),
        Map.entry("EXTENDER", "Extendió"), Map.entry("EMITIR", "Emitió"));
    private static final Map<String, String> ETIQUETAS_ACCION = Map.of(
        "CREAR", "Creación", "EDITAR", "Edición", "ELIMINAR", "Eliminación",
        "CHECKOUT", "Check-out", "CANCELAR", "Cancelación", "NO_SHOW", "No-show",
        "EXTENDER", "Extensión", "EMITIR", "Emisión");
    private final IAuditoriaEventoRepository eventos;

    public AuditoriaController(IAuditoriaEventoRepository eventos) {
        this.eventos = eventos;
    }

    @GetMapping
    public String listar(@RequestParam(defaultValue = "0") int page,
            @RequestParam(required = false) String buscar,
            @RequestParam(required = false) String usuario,
            @RequestParam(required = false) String accion,
            @RequestParam(required = false) String entidad,
            @RequestParam(required = false) String registro,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) String vista,
            Model model) {
        String buscarFiltro = limpio(buscar);
        String usuarioFiltro = limpio(usuario);
        String accionFiltro = limpio(accion);
        String entidadFiltro = limpio(entidad);
        String registroFiltro = limpio(registro);
        Specification<AuditoriaEvento> filtro = (root, query, cb) -> cb.conjunction();
        if (buscarFiltro != null) {
            String patron = "%" + buscarFiltro.toLowerCase(Locale.ROOT) + "%";
            filtro = filtro.and((root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("usuario")), patron),
                cb.like(cb.lower(root.get("entidad")), patron),
                cb.like(cb.lower(root.get("entidadId")), patron),
                cb.like(cb.lower(root.get("antes")), patron),
                cb.like(cb.lower(root.get("despues")), patron),
                cb.like(cb.lower(root.get("motivo")), patron)));
        }
        if (usuarioFiltro != null) {
            filtro = filtro.and((root, query, cb) -> cb.like(cb.lower(root.get("usuario")), "%" + usuarioFiltro.toLowerCase(Locale.ROOT) + "%"));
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
        LocalDate hoy = LocalDate.now(ZONA_HOTEL);
        LocalDate inicioSemana = hoy.minusDays(6);
        LocalDateTime desdeSemana = inicioSemana.atStartOfDay();
        LocalDateTime finHoy = hoy.plusDays(1).atStartOfDay();
        boolean mostrarOperadores = "operadores".equals(vista);
        List<ActividadOperador> actividadOperadores = mostrarOperadores
            ? eventos.resumirOperadores(desdeSemana, finHoy) : List.of();
        Map<LocalDate, List<AuditoriaEvento>> movimientosPorDia = resultado.getContent().stream()
            .collect(Collectors.groupingBy(e -> e.getFecha().toLocalDate(), LinkedHashMap::new, Collectors.toList()));
        boolean filtrosActivos = buscarFiltro != null || usuarioFiltro != null || accionFiltro != null
            || entidadFiltro != null || registroFiltro != null || desde != null || hasta != null;
        boolean sinFiltrosDeRegistro = buscarFiltro == null && usuarioFiltro == null
            && entidadFiltro == null && registroFiltro == null;
        String vistaActiva = vistaActiva(mostrarOperadores, sinFiltrosDeRegistro, accionFiltro,
            desde, hasta, hoy, inicioSemana);
        String tituloActividad = switch (vistaActiva) {
            case "hoy" -> "Movimientos de hoy";
            case "semana", "operadores" -> "Movimientos de los últimos 7 días";
            case "eliminaciones" -> "Eliminaciones de los últimos 7 días";
            default -> {
                if (sinFiltrosDeRegistro && "ELIMINAR".equals(accionFiltro) && desde == null && hasta == null) {
                    yield "Todas las eliminaciones";
                }
                yield filtrosActivos ? "Actividad filtrada" : "Actividad reciente";
            }
        };
        model.addAttribute("eventos", resultado);
        model.addAttribute("movimientosPorDia", movimientosPorDia);
        model.addAttribute("hoy", hoy);
        model.addAttribute("ayer", hoy.minusDays(1));
        model.addAttribute("inicioSemana", inicioSemana);
        model.addAttribute("movimientosHoy", eventos.countByFechaGreaterThanEqualAndFechaLessThan(hoy.atStartOfDay(), finHoy));
        model.addAttribute("totalHistorico", eventos.count());
        model.addAttribute("movimientosSemana", eventos.countByFechaGreaterThanEqualAndFechaLessThan(desdeSemana, finHoy));
        model.addAttribute("eliminacionesSemana",
            eventos.countByFechaGreaterThanEqualAndFechaLessThanAndAccion(desdeSemana, finHoy, "ELIMINAR"));
        model.addAttribute("operadoresSemana", mostrarOperadores
            ? actividadOperadores.size() : eventos.contarOperadores(desdeSemana, finHoy));
        model.addAttribute("mostrarOperadores", mostrarOperadores);
        model.addAttribute("actividadOperadores", actividadOperadores);
        model.addAttribute("vistaActiva", vistaActiva);
        model.addAttribute("tituloActividad", tituloActividad);
        model.addAttribute("filtrosActivos", filtrosActivos);
        model.addAttribute("abrirFiltros", usuarioFiltro != null || entidadFiltro != null || registroFiltro != null
            || ((desde != null || hasta != null) && vistaActiva.isEmpty()) || (accionFiltro != null
                && !List.of("ELIMINAR", "EDITAR", "CHECKOUT").contains(accionFiltro)));
        model.addAttribute("buscar", buscarFiltro);
        model.addAttribute("usuario", usuarioFiltro);
        model.addAttribute("accion", accionFiltro);
        model.addAttribute("entidad", entidadFiltro);
        model.addAttribute("registro", registroFiltro);
        model.addAttribute("desde", desde);
        model.addAttribute("hasta", hasta);
        model.addAttribute("acciones", List.of("CREAR", "EDITAR", "ELIMINAR", "CHECKOUT", "CANCELAR", "NO_SHOW", "EXTENDER", "EMITIR"));
        model.addAttribute("entidades", List.of("Estadía", "Consumo", "Habitación", "Cliente", "Categoría", "Producto", "Usuario", "Reserva", "Comprobante"));
        model.addAttribute("accionesVisibles", ACCIONES_VISIBLES);
        model.addAttribute("etiquetasAccion", ETIQUETAS_ACCION);
        return "auditoria/lista";
    }

    private static String vistaActiva(boolean mostrarOperadores, boolean sinFiltrosDeRegistro,
            String accion, LocalDate desde, LocalDate hasta, LocalDate hoy, LocalDate inicioSemana) {
        if (!sinFiltrosDeRegistro || !hoy.equals(hasta)) return "";
        if (hoy.equals(desde) && accion == null && !mostrarOperadores) return "hoy";
        if (!inicioSemana.equals(desde)) return "";
        if (accion == null) return mostrarOperadores ? "operadores" : "semana";
        return "ELIMINAR".equals(accion) && !mostrarOperadores ? "eliminaciones" : "";
    }

    private static String limpio(String valor) {
        if (valor == null || valor.isBlank()) return null;
        String limpio = valor.trim();
        return limpio.length() > 100 ? limpio.substring(0, 100) : limpio;
    }
}
