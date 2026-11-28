package com.proyecto.servicios.service.Impl;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.proyecto.servicios.service.TotpService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Map;

/**
 * Implementación TOTP compatible con Google Authenticator:
 * HMAC-SHA1, intervalos de 30 segundos y códigos de 6 dígitos.
 */
@Service
public class TotpServiceImpl implements TotpService {

    static final int PERIODO_SEGUNDOS = 30;
    static final int DIGITOS = 6;
    private static final int VENTANA = 1;
    private static final int BYTES_SECRETO = 20;
    private static final int TAMANO_QR = 300;
    private static final String ALFABETO_BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    private final SecureRandom random = new SecureRandom();
    private final Clock clock;

    @Value("${totp.emisor:Banco GestoPago}")
    private String emisor = "Banco GestoPago";

    public TotpServiceImpl() {
        this(Clock.systemUTC());
    }

    TotpServiceImpl(Clock clock) {
        this.clock = clock;
    }

    @Override
    public String generarSecreto() {
        byte[] bytes = new byte[BYTES_SECRETO];
        random.nextBytes(bytes);
        return base32Encode(bytes);
    }

    @Override
    public String construirUriOtpauth(String cuenta, String secretoBase32) {
        String etiqueta = codificar(emisor + ":" + cuenta);
        return "otpauth://totp/" + etiqueta
                + "?secret=" + secretoBase32
                + "&issuer=" + codificar(emisor)
                + "&algorithm=SHA1&digits=" + DIGITOS + "&period=" + PERIODO_SEGUNDOS;
    }

    @Override
    public byte[] generarQrPng(String contenido) {
        try {
            BitMatrix matriz = new QRCodeWriter().encode(contenido, BarcodeFormat.QR_CODE, TAMANO_QR, TAMANO_QR,
                    Map.of(EncodeHintType.MARGIN, 1, EncodeHintType.CHARACTER_SET, "UTF-8"));
            BufferedImage imagen = new BufferedImage(matriz.getWidth(), matriz.getHeight(), BufferedImage.TYPE_INT_RGB);
            for (int x = 0; x < matriz.getWidth(); x++) {
                for (int y = 0; y < matriz.getHeight(); y++) {
                    imagen.setRGB(x, y, matriz.get(x, y) ? 0x000000 : 0xFFFFFF);
                }
            }
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            ImageIO.write(imagen, "PNG", salida);
            return salida.toByteArray();
        } catch (WriterException | IOException e) {
            throw new IllegalStateException("No se pudo generar el código QR.", e);
        }
    }

    @Override
    public long verificarCodigo(String secretoBase32, String codigo, Long ultimoPasoUsado) {
        if (secretoBase32 == null || codigo == null || !codigo.matches("^\\d{" + DIGITOS + "}$")) {
            return -1;
        }
        byte[] clave = base32Decode(secretoBase32);
        long pasoActual = clock.instant().getEpochSecond() / PERIODO_SEGUNDOS;
        byte[] esperado = codigo.getBytes(StandardCharsets.US_ASCII);
        for (long paso = pasoActual - VENTANA; paso <= pasoActual + VENTANA; paso++) {
            if (ultimoPasoUsado != null && paso <= ultimoPasoUsado) {
                continue;
            }
            byte[] calculado = generarCodigo(clave, paso).getBytes(StandardCharsets.US_ASCII);
            if (MessageDigest.isEqual(calculado, esperado)) {
                return paso;
            }
        }
        return -1;
    }

    /** Código TOTP para un intervalo concreto (RFC 4226 con contador = intervalo). */
    String generarCodigo(byte[] clave, long paso) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(clave, "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(8).putLong(paso).array());
            int offset = hash[hash.length - 1] & 0x0F;
            int binario = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);
            return String.format("%0" + DIGITOS + "d", binario % 1_000_000);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA1 no disponible.", e);
        }
    }

    static String base32Encode(byte[] datos) {
        StringBuilder sb = new StringBuilder();
        int buffer = 0;
        int bits = 0;
        for (byte b : datos) {
            buffer = (buffer << 8) | (b & 0xFF);
            bits += 8;
            while (bits >= 5) {
                sb.append(ALFABETO_BASE32.charAt((buffer >> (bits - 5)) & 0x1F));
                bits -= 5;
            }
        }
        if (bits > 0) {
            sb.append(ALFABETO_BASE32.charAt((buffer << (5 - bits)) & 0x1F));
        }
        return sb.toString();
    }

    static byte[] base32Decode(String texto) {
        String limpio = texto.replace("=", "").replace(" ", "").toUpperCase();
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        int buffer = 0;
        int bits = 0;
        for (char c : limpio.toCharArray()) {
            int valor = ALFABETO_BASE32.indexOf(c);
            if (valor < 0) {
                throw new IllegalArgumentException("Secreto Base32 inválido.");
            }
            buffer = (buffer << 5) | valor;
            bits += 5;
            if (bits >= 8) {
                salida.write((buffer >> (bits - 8)) & 0xFF);
                bits -= 8;
            }
        }
        return salida.toByteArray();
    }

    private static String codificar(String valor) {
        return URLEncoder.encode(valor, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
