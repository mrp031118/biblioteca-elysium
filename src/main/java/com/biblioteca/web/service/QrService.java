package com.biblioteca.web.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;

import org.springframework.stereotype.Service;


import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

/** Genera la imagen del código QR del carné (con ZXing). */
@Service 
public class QrService {

    public byte[] generarPng(String texto, int tamano) {
        try {
            Map<EncodeHintType, Object> opciones = new EnumMap<>(EncodeHintType.class);
            opciones.put(EncodeHintType.MARGIN, 1);
            opciones.put(EncodeHintType.CHARACTER_SET, "UTF-8");
 
            BitMatrix matriz = new QRCodeWriter().encode(texto, BarcodeFormat.QR_CODE, tamano, tamano, opciones);
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matriz, "PNG", salida);
            return salida.toByteArray();
        } catch (WriterException | IOException e) {
            throw new IllegalStateException("No se pudo generar el código QR", e);
        }
    }

}
