package com.hotel_colibri.api_rest.service;

import com.hotel_colibri.api_rest.model.dto.CotizacionResponse;
import com.hotel_colibri.api_rest.model.dto.FacturaRequest;
import com.hotel_colibri.api_rest.model.dto.JsonLdMapper;
import com.hotel_colibri.api_rest.model.dto.PagoRequest;
import com.hotel_colibri.api_rest.model.dto.ReservaRequest;
import com.hotel_colibri.api_rest.model.dto.ReservaResponse;
import com.hotel_colibri.api_rest.model.entity.EstadoReserva;
import com.hotel_colibri.api_rest.model.entity.Habitacion;
import com.hotel_colibri.api_rest.model.entity.Huesped;
import com.hotel_colibri.api_rest.model.entity.Reserva;
import com.hotel_colibri.api_rest.exception.CapacidadExcedidaException;
import com.hotel_colibri.api_rest.exception.FechasInvalidasException;
import com.hotel_colibri.api_rest.exception.HabitacionInactivaException;
import com.hotel_colibri.api_rest.exception.RecursoDuplicadoException;
import com.hotel_colibri.api_rest.exception.RecursoNoEncontradoException;
import com.hotel_colibri.api_rest.exception.TransicionEstadoInvalidaException;
import com.hotel_colibri.api_rest.exception.TraslapeReservaException;
import com.hotel_colibri.api_rest.repository.HabitacionRepository;
import com.hotel_colibri.api_rest.repository.HuespedRepository;
import com.hotel_colibri.api_rest.repository.ReservaRepository;
import com.hotel_colibri.api_rest.soap.DivisasClient;
import com.hotel_colibri.api_rest.soap.PagosClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

@Service
public class ReservaService {

    private final ReservaRepository reservas;
    private final HabitacionRepository habitaciones;
    private final HuespedRepository huespedes;
    private final DivisasClient divisas;
    private final PagosClient pagos;
    private final Clock reloj;

    public ReservaService(ReservaRepository reservas, HabitacionRepository habitaciones,
                          HuespedRepository huespedes, DivisasClient divisas, PagosClient pagos, Clock reloj) {
        this.reservas = reservas;
        this.habitaciones = habitaciones;
        this.huespedes = huespedes;
        this.divisas = divisas;
        this.pagos = pagos;
        this.reloj = reloj;
    }

    @Transactional
    public ReservaResponse crear(ReservaRequest req) {
        LocalDate entrada = req.fechaEntrada();
        LocalDate salida = req.fechaSalida();

        // 1. Fechas
        if (!salida.isAfter(entrada)) {
            throw new FechasInvalidasException("La fecha de salida debe ser posterior a la fecha de entrada.");
        }
        if (entrada.isBefore(LocalDate.now(reloj))) {
            throw new FechasInvalidasException("La fecha de entrada no puede estar en el pasado.");
        }

        // 2. Existencia. La fila de la habitacion queda bloqueada (PESSIMISTIC_WRITE) hasta el commit,
        //    asi dos reservas simultaneas de la misma habitacion se validan una despues de otra.
        Huesped huesped = huespedes.findById(req.huespedId())
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "No existe el huésped con id " + req.huespedId() + "."));
        String numero = req.numeroHabitacion().trim();
        Habitacion habitacion = habitaciones.findByNumeroParaActualizar(numero)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe la habitación " + numero + "."));

        // 3. Habitacion activa
        if (!habitacion.isActiva()) {
            throw new HabitacionInactivaException("La habitación " + numero + " no está disponible para reservar.");
        }
        // 4. Capacidad
        if (req.numeroHuespedes() > habitacion.getCapacidad()) {
            throw new CapacidadExcedidaException("La habitación " + numero + " admite máximo "
                    + habitacion.getCapacidad() + " huésped(es); se solicitaron " + req.numeroHuespedes() + ".");
        }
        // 5. No traslape
        if (reservas.existeTraslape(habitacion.getId(), entrada, salida)) {
            throw new TraslapeReservaException("La habitación " + numero + " ya está reservada en parte del periodo "
                    + entrada + " a " + salida + ".");
        }

        // 6. Total calculado por el servidor
        long noches = ChronoUnit.DAYS.between(entrada, salida);
        BigDecimal total = habitacion.getPrecioNoche()
                .multiply(BigDecimal.valueOf(noches))
                .setScale(2, RoundingMode.HALF_UP);

        Reserva r = new Reserva();
        r.setHuesped(huesped);
        r.setHabitacion(habitacion);
        r.setFechaEntrada(entrada);
        r.setFechaSalida(salida);
        r.setNumeroHuespedes(req.numeroHuespedes());
        r.setEstado(EstadoReserva.PENDIENTE);
        r.setTotalMxn(total);
        return JsonLdMapper.reserva(reservas.save(r));
    }

    @Transactional(readOnly = true)
    public ReservaResponse obtener(Long id) {
        return JsonLdMapper.reserva(buscar(id));
    }

    @Transactional(readOnly = true)
    public List<ReservaResponse> listar(EstadoReserva estado, Long huespedId) {
        return reservas.buscar(estado, huespedId).stream().map(JsonLdMapper::reserva).toList();
    }

    /** Cotiza el total de la reserva en otra moneda. La conversion la hace el servicio de divisas. */
    @Transactional(readOnly = true)
    public CotizacionResponse cotizar(Long id, String moneda) {
        Reserva r = buscar(id);
        String destino = moneda.trim().toUpperCase(Locale.ROOT);
        BigDecimal precio = JsonLdMapper.MXN.equals(destino)
                ? r.getTotalMxn()
                : divisas.convertir(r.getTotalMxn(), JsonLdMapper.MXN, destino);
        return JsonLdMapper.cotizacion(r, precio, destino);
    }

    // ------------------------------------------------ ciclo de vida (seccion 6.3)

    /**
     * Composicion de servicios (6.4): 1) la reserva debe estar PENDIENTE; 2) si la moneda no es MXN se
     * convierte el total con Divisas.convertir; 3) se cobra con Pagos.autorizarPago usando RES-{id};
     * 4) se guardan folio, moneda y monto pagados y la reserva pasa a CONFIRMADA.
     * Si cualquier paso falla se lanza la excepcion, la transaccion hace rollback y la reserva sigue PENDIENTE.
     */
    @Transactional
    public ReservaResponse pagar(Long id, PagoRequest req) {
        Reserva r = buscar(id);
        exigirEstado(r, "pagar", EstadoReserva.PENDIENTE);
        String moneda = req.moneda().trim().toUpperCase(Locale.ROOT);
        BigDecimal monto = JsonLdMapper.MXN.equals(moneda)
                ? r.getTotalMxn()
                : divisas.convertir(r.getTotalMxn(), JsonLdMapper.MXN, moneda);
        String folio = pagos.autorizarPago(JsonLdMapper.folioReserva(r), monto, moneda, req.tokenTarjeta().trim());
        r.setFolioPago(folio);
        r.setMonedaPago(moneda);
        r.setMontoPagado(monto);
        r.setEstado(EstadoReserva.CONFIRMADA);
        return JsonLdMapper.reserva(r);
    }

    /** Regla 8: solo se factura una reserva pagada (CONFIRMADA, EN_CURSO o FINALIZADA) y una sola vez. */
    @Transactional
    public ReservaResponse facturar(Long id, FacturaRequest req) {
        Reserva r = buscar(id);
        exigirEstado(r, "facturar", EstadoReserva.CONFIRMADA, EstadoReserva.EN_CURSO, EstadoReserva.FINALIZADA);
        if (r.getFolioFactura() != null) {
            throw new RecursoDuplicadoException("La reserva " + JsonLdMapper.folioReserva(r)
                    + " ya tiene la factura " + r.getFolioFactura() + ".");
        }
        String folioFactura = pagos.emitirFactura(r.getFolioPago(), req.rfc().trim(), req.razonSocial().trim());
        r.setFolioFactura(folioFactura);
        return JsonLdMapper.reserva(r);
    }

    /** Regla 9: al cancelar una reserva CONFIRMADA se reembolsa el pago; una PENDIENTE solo se cancela. */
    @Transactional
    public ReservaResponse cancelar(Long id) {
        Reserva r = buscar(id);
        exigirEstado(r, "cancelar", EstadoReserva.PENDIENTE, EstadoReserva.CONFIRMADA);
        if (r.getEstado() == EstadoReserva.CONFIRMADA) {
            pagos.reembolsarPago(r.getFolioPago());
        }
        r.setEstado(EstadoReserva.CANCELADA);
        return JsonLdMapper.reserva(r);
    }

    /** Check-in: CONFIRMADA -> EN_CURSO. */
    @Transactional
    public ReservaResponse registrarLlegada(Long id) {
        Reserva r = buscar(id);
        exigirEstado(r, "registrar la llegada de", EstadoReserva.CONFIRMADA);
        r.setEstado(EstadoReserva.EN_CURSO);
        return JsonLdMapper.reserva(r);
    }

    /** Check-out: EN_CURSO -> FINALIZADA. */
    @Transactional
    public ReservaResponse registrarSalida(Long id) {
        Reserva r = buscar(id);
        exigirEstado(r, "registrar la salida de", EstadoReserva.EN_CURSO);
        r.setEstado(EstadoReserva.FINALIZADA);
        return JsonLdMapper.reserva(r);
    }

    /** Cualquier transicion fuera del ciclo de vida se rechaza con 409. */
    private void exigirEstado(Reserva r, String accion, EstadoReserva... permitidos) {
        if (!List.of(permitidos).contains(r.getEstado())) {
            throw new TransicionEstadoInvalidaException("No se puede " + accion + " la reserva "
                    + JsonLdMapper.folioReserva(r) + " porque está " + r.getEstado() + ".");
        }
    }

    private Reserva buscar(Long id) {
        return reservas.buscarConDetalle(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe la reserva con id " + id + "."));
    }
}
