package com.hotel_colibri.api_rest.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Reserva en JSON-LD (schema.org/LodgingReservation). Propiedades propias: estadoHotel y los datos
 * de pago y factura (folioPago, monedaPago, montoPagado, folioFactura), que se omiten mientras no existan.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ReservaResponse(
        @JsonProperty("@context") String context,
        @JsonProperty("@type") String type,
        @JsonProperty("@id") String id,
        String reservationId,
        String reservationStatus,
        LocalDate checkinTime,
        LocalDate checkoutTime,
        int numAdults,
        Persona underName,
        Habitacion reservationFor,
        BigDecimal totalPrice,
        String priceCurrency,
        String estadoHotel,
        String folioPago,
        String monedaPago,
        BigDecimal montoPagado,
        String folioFactura) {

    public record Persona(@JsonProperty("@type") String type, Long identifier, String name, String email) {
    }

    public record Habitacion(@JsonProperty("@type") String type, String identifier, String name) {
    }
}
