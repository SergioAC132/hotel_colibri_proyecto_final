package com.hotel_colibri.api_rest.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Solicitud de pago. No lleva monto: sale del total de la reserva convertido por el servicio de divisas. */
public record PagoRequest(
        @Schema(example = "USD")
        @NotBlank(message = "es obligatoria")
        @Pattern(regexp = "^[A-Za-z]{3}$", message = "debe ser un código de moneda de 3 letras")
        String moneda,

        @Schema(example = "tok_aprobada")
        @NotBlank(message = "es obligatorio")
        String tokenTarjeta) {
}
