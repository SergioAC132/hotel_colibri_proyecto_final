package com.hotel_colibri.api_rest.soap;

import com.hotel_colibri.api_rest.exception.ServicioNoDisponibleException;
import com.hotel_colibri.api_rest.exception.SoapFaultException;
import com.hotel_colibri.api_rest.soap.pagos.generated.Pagos;
import com.hotel_colibri.api_rest.soap.pagos.generated.PagosService;
import jakarta.xml.ws.BindingProvider;
import jakarta.xml.ws.WebServiceException;
import jakarta.xml.ws.soap.SOAPFaultException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.xml.namespace.QName;
import java.math.BigDecimal;
import java.net.URL;
import java.util.Map;
import java.util.function.Function;

/**
 * Adaptador del servicio SOAP de pagos y facturacion. Oculta JAX-WS al resto de la aplicacion y
 * traduce los errores a excepciones propias.
 */
@Component
public class PagosClient {

    private static final Logger log = LoggerFactory.getLogger(PagosClient.class);

    private static final String WSDL_CLASSPATH = "/wsdl/pagos.wsdl";
    private static final QName SERVICIO = new QName("http://hotelcolibri.mx/pagos", "PagosService");
    private static final String CONNECT_TIMEOUT = "com.sun.xml.ws.connect.timeout";
    private static final String REQUEST_TIMEOUT = "com.sun.xml.ws.request.timeout";

    /** El Service es costoso de crear y thread-safe: se crea una sola vez desde el WSDL local. */
    private final PagosService service;
    private final String endpoint;
    private final int timeoutMs;

    public PagosClient(@Value("${soap.pagos.url}") String endpoint,
                       @Value("${soap.timeout-ms:3000}") int timeoutMs) {
        URL wsdl = PagosClient.class.getResource(WSDL_CLASSPATH);
        if (wsdl == null) {
            throw new IllegalStateException("No se encontro " + WSDL_CLASSPATH + " en el classpath");
        }
        this.service = new PagosService(wsdl, SERVICIO);
        this.endpoint = endpoint;
        this.timeoutMs = timeoutMs;
    }

    /** Devuelve el folio del pago aprobado, p. ej. PAG-000001. */
    public String autorizarPago(String referencia, BigDecimal monto, String moneda, String tokenTarjeta) {
        return invocar("autorizarPago", port -> port.autorizarPago(referencia, monto, moneda, tokenTarjeta));
    }

    /** Devuelve APROBADO o REEMBOLSADO. */
    public String consultarPago(String folioPago) {
        return invocar("consultarPago", port -> port.consultarPago(folioPago));
    }

    public boolean reembolsarPago(String folioPago) {
        return invocar("reembolsarPago", port -> Boolean.TRUE.equals(port.reembolsarPago(folioPago)));
    }

    /** Devuelve el folio de la factura, p. ej. FAC-000001. */
    public String emitirFactura(String folioPago, String rfc, String razonSocial) {
        return invocar("emitirFactura", port -> port.emitirFactura(folioPago, rfc, razonSocial));
    }

    /** El port NO es thread-safe: se obtiene uno nuevo en cada llamada. */
    private Pagos nuevoPort() {
        Pagos port = service.getPagos();
        Map<String, Object> ctx = ((BindingProvider) port).getRequestContext();
        ctx.put(BindingProvider.ENDPOINT_ADDRESS_PROPERTY, endpoint);
        ctx.put(CONNECT_TIMEOUT, timeoutMs);
        ctx.put(REQUEST_TIMEOUT, timeoutMs);
        return port;
    }

    private <T> T invocar(String operacion, Function<Pagos, T> llamada) {
        try {
            return llamada.apply(nuevoPort());
        } catch (SOAPFaultException e) {
            String codigo = DivisasClient.codigoFault(e);
            log.info("Pagos.{} respondio fault {}: {}", operacion, codigo, e.getFault().getFaultString());
            throw new SoapFaultException(codigo, e.getFault().getFaultString());
        } catch (WebServiceException e) {
            throw new ServicioNoDisponibleException("pagos", e);
        }
    }
}
