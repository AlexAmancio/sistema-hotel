package com.example.sistemahotel.servicios;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import com.example.sistemahotel.modelos.AuditoriaEvento;
import com.example.sistemahotel.modelos.Cliente;
import com.example.sistemahotel.modelos.Consumo;
import com.example.sistemahotel.modelos.Registro;
import com.example.sistemahotel.repositories.IAuditoriaEventoRepository;

import jakarta.persistence.EntityManager;

@Tag("unitaria")
class AuditoriaOperacionesTest {
    @Mock private EntityManager entityManager;
    @Mock private IAuditoriaEventoRepository eventos;
    @Mock private PlatformTransactionManager transactionManager;
    @Mock private ProceedingJoinPoint llamada;
    @Mock private Signature firma;

    private AutoCloseable mocks;
    private AuditoriaOperaciones auditoria;

    @BeforeEach
    void preparar() {
        mocks = MockitoAnnotations.openMocks(this);
        when(transactionManager.getTransaction(any())).thenAnswer(i -> new SimpleTransactionStatus());
        when(llamada.getSignature()).thenReturn(firma);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken("recepcion", "", java.util.List.of()));
        auditoria = new AuditoriaOperaciones(entityManager, eventos, transactionManager);
    }

    @AfterEach
    void cerrar() throws Exception {
        SecurityContextHolder.clearContext();
        mocks.close();
    }

    @Test
    void registraEliminacionConUsuarioYEstadoAnterior() throws Throwable {
        Cliente cliente = new Cliente();
        cliente.setId(7);
        when(firma.getName()).thenReturn("eliminar");
        when(llamada.getTarget()).thenReturn(new ClienteService());
        when(llamada.getArgs()).thenReturn(new Object[] {7});
        when(entityManager.find(Cliente.class, 7)).thenReturn(cliente);

        auditoria.registrar(llamada);

        ArgumentCaptor<AuditoriaEvento> captor = ArgumentCaptor.forClass(AuditoriaEvento.class);
        verify(eventos).save(captor.capture());
        AuditoriaEvento evento = captor.getValue();
        assertEquals("recepcion", evento.getUsuario());
        assertEquals("ELIMINAR", evento.getAccion());
        assertEquals("Cliente", evento.getEntidad());
        assertEquals("7", evento.getEntidadId());
        assertEquals("Cliente #7", evento.getAntes());
        assertNull(evento.getDespues());
    }

    @Test
    void registraCambioDePagoSinGuardarDatosPersonales() throws Throwable {
        Registro anterior = new Registro();
        anterior.setId(80);
        anterior.setMontoPagado(0.0);
        Registro nuevo = new Registro();
        nuevo.setId(80);
        nuevo.setMontoPagado(240.0);
        when(firma.getName()).thenReturn("guardar");
        when(llamada.getTarget()).thenReturn(new RegistroService());
        when(llamada.getArgs()).thenReturn(new Object[] {nuevo});
        when(entityManager.find(Registro.class, 80)).thenReturn(anterior);

        auditoria.registrar(llamada);

        ArgumentCaptor<AuditoriaEvento> captor = ArgumentCaptor.forClass(AuditoriaEvento.class);
        verify(eventos).save(captor.capture());
        assertEquals("EDITAR", captor.getValue().getAccion());
        assertTrue(captor.getValue().getAntes().contains("Pagado S/ 0.0"));
        assertTrue(captor.getValue().getDespues().contains("Pagado S/ 240.0"));
    }

    @Test
    void conservaElConceptoDeUnConsumoSinDocumentosNiCorreos() throws Throwable {
        Consumo consumo = new Consumo();
        consumo.setId(42);
        consumo.setDescripcion("Agua para 49027320 user@example.com");
        consumo.setMonto(5);
        when(firma.getName()).thenReturn("eliminar");
        when(llamada.getTarget()).thenReturn(new ConsumoService());
        when(llamada.getArgs()).thenReturn(new Object[] {42});
        when(entityManager.find(Consumo.class, 42)).thenReturn(consumo);

        auditoria.registrar(llamada);

        ArgumentCaptor<AuditoriaEvento> captor = ArgumentCaptor.forClass(AuditoriaEvento.class);
        verify(eventos).save(captor.capture());
        assertTrue(captor.getValue().getAntes().contains("Concepto Agua"));
        assertTrue(captor.getValue().getAntes().contains("[documento]"));
        assertTrue(captor.getValue().getAntes().contains("[correo]"));
    }

    @Test
    void noRegistraOperacionFallida() throws Throwable {
        when(firma.getName()).thenReturn("eliminar");
        when(llamada.getTarget()).thenReturn(new ClienteService());
        when(llamada.getArgs()).thenReturn(new Object[] {7});
        when(llamada.proceed()).thenThrow(new IllegalArgumentException("Bloqueado"));

        assertThrows(IllegalArgumentException.class, () -> auditoria.registrar(llamada));
        verify(eventos, never()).save(any());
    }

    @Test
    void noRegistraExtensionRechazada() throws Throwable {
        Registro anterior = new Registro();
        anterior.setId(80);
        when(firma.getName()).thenReturn("extenderEstadia");
        when(llamada.getTarget()).thenReturn(new RegistroService());
        when(llamada.getArgs()).thenReturn(new Object[] {80, 3});
        when(entityManager.find(Registro.class, 80)).thenReturn(anterior);
        when(llamada.proceed()).thenReturn(false);

        assertEquals(false, auditoria.registrar(llamada));
        verify(eventos, never()).save(any());
    }
}
