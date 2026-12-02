package com.example.sistemahotel.servicios;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.example.sistemahotel.modelos.AuditoriaEvento;
import com.example.sistemahotel.modelos.Categoria;
import com.example.sistemahotel.modelos.Cliente;
import com.example.sistemahotel.modelos.Comprobante;
import com.example.sistemahotel.modelos.Consumo;
import com.example.sistemahotel.modelos.Habitacion;
import com.example.sistemahotel.modelos.ProductoConsumo;
import com.example.sistemahotel.modelos.Registro;
import com.example.sistemahotel.modelos.Reserva;
import com.example.sistemahotel.modelos.Usuario;
import com.example.sistemahotel.repositories.IAuditoriaEventoRepository;

import jakarta.persistence.EntityManager;
import jakarta.servlet.http.HttpServletRequest;

/** Registra cambios confirmados en la misma transacción que la operación. */
@Aspect
@Component
public class AuditoriaOperaciones {
    private static final ZoneId ZONA_HOTEL = ZoneId.of("America/Lima");

    private final EntityManager entityManager;
    private final IAuditoriaEventoRepository eventos;
    private final TransactionTemplate transaccion;

    public AuditoriaOperaciones(EntityManager entityManager, IAuditoriaEventoRepository eventos,
            PlatformTransactionManager transactionManager) {
        this.entityManager = entityManager;
        this.eventos = eventos;
        this.transaccion = new TransactionTemplate(transactionManager);
    }

    @Around("execution(* com.example.sistemahotel.servicios.*Service.guardar(..))"
        + " || execution(* com.example.sistemahotel.servicios.*Service.eliminar(..))"
        + " || execution(* com.example.sistemahotel.servicios.ConsumoService.agregar(..))"
        + " || execution(* com.example.sistemahotel.servicios.ComprobanteService.emitir(..))"
        + " || execution(* com.example.sistemahotel.servicios.ReservaService.crear(..))"
        + " || execution(* com.example.sistemahotel.servicios.RegistroService.hacerCheckout(..))"
        + " || execution(* com.example.sistemahotel.servicios.RegistroService.cancelar(..))"
        + " || execution(* com.example.sistemahotel.servicios.RegistroService.marcarNoShow(..))"
        + " || execution(* com.example.sistemahotel.servicios.RegistroService.extenderEstadia(..))")
    public Object registrar(ProceedingJoinPoint llamada) {
        return transaccion.execute(status -> {
            String metodo = llamada.getSignature().getName();
            String servicio = llamada.getTarget().getClass().getSimpleName();
            Object[] args = llamada.getArgs();
            Class<?> tipo = tipoEntidad(servicio);
            String idAntes = idAntes(metodo, args);
            // Algunas pantallas editan una entidad ya administrada por JPA antes
            // de invocar guardar(). En ese caso no hay estado anterior fiable.
            boolean yaModificadaEnMemoria = "guardar".equals(metodo)
                && args.length > 0 && entityManager.contains(args[0]);
            String antes = tipo != null && idAntes != null && !yaModificadaEnMemoria
                ? resumen(entityManager.find(tipo, Integer.valueOf(idAntes))) : null;
            boolean comprobanteExistente = "emitir".equals(metodo)
                && entityManager.createQuery("select count(c) from Comprobante c where c.registro.id = :registroId", Long.class)
                    .setParameter("registroId", ((Registro) args[0]).getId())
                    .getSingleResult() > 0;
            try {
                Object resultado = llamada.proceed();
                if ("extenderEstadia".equals(metodo) && Boolean.FALSE.equals(resultado)) {
                    return resultado;
                }
                if (comprobanteExistente || (esCambioDeEstado(metodo) && antes == null)) {
                    return resultado;
                }
                String accion = accion(metodo, idAntes);
                String entidad = nombreEntidad(servicio);
                String entidadId = idDespues(metodo, args, resultado, idAntes);
                String despues = resumenPosterior(metodo, args, resultado, tipo, entidadId);
                HttpServletRequest request = requestActual();
                Authentication auth = SecurityContextHolder.getContext().getAuthentication();
                String usuario = auth != null && auth.isAuthenticated()
                    && !"anonymousUser".equals(auth.getName()) ? auth.getName() : "sistema";
                String motivo = request == null ? null : redactar(request.getParameter("motivo"), 300);
                eventos.save(new AuditoriaEvento(
                    LocalDateTime.now(ZONA_HOTEL), usuario,
                    request == null ? null : recortar(request.getRemoteAddr(), 45),
                    accion, entidad, entidadId, antes, despues, motivo));
                return resultado;
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable e) {
                throw new IllegalStateException("No se pudo completar la operación auditada", e);
            }
        });
    }

    private static Class<?> tipoEntidad(String servicio) {
        return switch (servicio) {
            case "CategoriaService" -> Categoria.class;
            case "ClienteService" -> Cliente.class;
            case "HabitacionService" -> Habitacion.class;
            case "ProductoConsumoService" -> ProductoConsumo.class;
            case "RegistroService" -> Registro.class;
            case "UsuarioService" -> Usuario.class;
            case "ConsumoService" -> Consumo.class;
            case "ComprobanteService" -> Comprobante.class;
            case "ReservaService" -> Reserva.class;
            default -> null;
        };
    }

    private static String nombreEntidad(String servicio) {
        return switch (servicio) {
            case "RegistroService" -> "Estadía";
            case "ProductoConsumoService" -> "Producto";
            case "HabitacionService" -> "Habitación";
            case "CategoriaService" -> "Categoría";
            default -> servicio.replace("Service", "");
        };
    }

    private static String idAntes(String metodo, Object[] args) {
        if (args.length == 0) return null;
        if ("guardar".equals(metodo)) {
            int id = idDe(args[0]);
            return id > 0 ? String.valueOf(id) : null;
        }
        if (args[0] instanceof Integer id) return String.valueOf(id);
        return null;
    }

    private static String idDespues(String metodo, Object[] args, Object resultado, String idAntes) {
        if ("guardar".equals(metodo)) return String.valueOf(idDe(args[0]));
        if ("crear".equals(metodo) || "emitir".equals(metodo)) return String.valueOf(idDe(resultado));
        if ("agregar".equals(metodo)) return null;
        return idAntes;
    }

    private String resumenPosterior(String metodo, Object[] args, Object resultado,
            Class<?> tipo, String id) {
        if ("eliminar".equals(metodo)) return null;
        if ("guardar".equals(metodo)) return resumen(args[0]);
        if ("crear".equals(metodo) || "emitir".equals(metodo)) return resumen(resultado);
        if ("agregar".equals(metodo)) {
            return "Estadía #" + ((Registro) args[0]).getId() + " · Monto S/ " + args[2];
        }
        return tipo == null || id == null ? null : resumen(entityManager.find(tipo, Integer.valueOf(id)));
    }

    private static String accion(String metodo, String idAntes) {
        return switch (metodo) {
            case "guardar" -> idAntes == null ? "CREAR" : "EDITAR";
            case "eliminar" -> "ELIMINAR";
            case "agregar", "crear" -> "CREAR";
            case "emitir" -> "EMITIR";
            case "hacerCheckout" -> "CHECKOUT";
            case "cancelar" -> "CANCELAR";
            case "marcarNoShow" -> "NO_SHOW";
            case "extenderEstadia" -> "EXTENDER";
            default -> metodo.toUpperCase();
        };
    }

    private static boolean esCambioDeEstado(String metodo) {
        return "hacerCheckout".equals(metodo) || "cancelar".equals(metodo)
            || "marcarNoShow".equals(metodo) || "extenderEstadia".equals(metodo);
    }

    private static int idDe(Object entidad) {
        if (entidad instanceof Registro x) return x.getId();
        if (entidad instanceof Cliente x) return x.getId();
        if (entidad instanceof Habitacion x) return x.getId();
        if (entidad instanceof Categoria x) return x.getId();
        if (entidad instanceof ProductoConsumo x) return x.getId();
        if (entidad instanceof Consumo x) return x.getId();
        if (entidad instanceof Usuario x) return x.getId();
        if (entidad instanceof Reserva x) return x.getId();
        if (entidad instanceof Comprobante x) return x.getId();
        return 0;
    }

    private static String resumen(Object entidad) {
        if (entidad == null) return null;
        List<String> partes = new ArrayList<>();
        if (entidad instanceof Registro x) {
            partes.add("Habitación " + (x.getHabitacion() == null ? "—" : x.getHabitacion().getNumero()));
            partes.add("Estado " + x.getEstado());
            partes.add("Noches " + x.getNoches());
            partes.add("Tarifa S/ " + x.getTarifa());
            partes.add("Pagado S/ " + x.getMontoPagado());
            partes.add("Método " + x.getMetodoPago());
        } else if (entidad instanceof Consumo x) {
            partes.add("Estadía #" + (x.getRegistro() == null ? "—" : x.getRegistro().getId()));
            if (x.getDescripcion() != null && !x.getDescripcion().isBlank()) {
                partes.add("Concepto " + redactar(x.getDescripcion(), 120));
            }
            partes.add("Monto S/ " + x.getMonto());
        } else if (entidad instanceof Habitacion x) {
            partes.add("Número " + x.getNumero());
            partes.add("Estado " + x.getEstado());
            partes.add("Aforo " + x.getAforo());
        } else if (entidad instanceof Categoria x) {
            partes.add("Categoría " + x.getNombre());
            partes.add("Precio S/ " + x.getPrecio());
            partes.add("Temporada alta S/ " + x.getPrecioTemporadaAlta());
        } else if (entidad instanceof ProductoConsumo x) {
            partes.add("Producto " + x.getNombre());
            partes.add("Precio S/ " + x.getPrecioSugerido());
            partes.add("Activo " + x.isActivo());
        } else if (entidad instanceof Usuario x) {
            partes.add("Usuario " + x.getUsername());
            partes.add("Administrador " + x.isEsAdmin());
            partes.add("Activo " + x.isActivo());
        } else if (entidad instanceof Cliente x) {
            partes.add("Cliente #" + x.getId());
            String nombre = ((x.getNombres() == null ? "" : x.getNombres())
                + " " + (x.getApellidos() == null ? "" : x.getApellidos())).trim();
            if (!nombre.isBlank()) partes.add("Nombre " + redactar(nombre, 160));
        } else if (entidad instanceof Reserva x) {
            partes.add("Reserva #" + x.getId());
        } else if (entidad instanceof Comprobante x) {
            partes.add("Comprobante #" + x.getId());
        }
        return recortar(String.join(" · ", partes), 1000);
    }

    private static HttpServletRequest requestActual() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            return attrs.getRequest();
        }
        return null;
    }

    private static String recortar(String valor, int limite) {
        if (valor == null || valor.isBlank()) return null;
        return valor.length() > limite ? valor.substring(0, limite) : valor;
    }

    private static String redactar(String valor, int limite) {
        if (valor == null) return null;
        return recortar(valor
            .replaceAll("(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b", "[correo]")
            .replaceAll("\\b\\d{8}\\b", "[documento]"), limite);
    }
}
