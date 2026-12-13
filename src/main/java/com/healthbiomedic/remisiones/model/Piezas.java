package com.healthbiomedic.remisiones.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Lista de piezas de un equipo guardada como texto, una por línea: "cantidad|nombre".
 * Ejemplo: "10|Pinza bayoneta" -> 10 unidades de "Pinza bayoneta".
 */
public final class Piezas {

    public static final int MAX_PIEZAS = 80;

    public record Pieza(int cantidad, String nombre) { }

    private Piezas() { }

    public static List<Pieza> leer(String texto) {
        List<Pieza> lista = new ArrayList<>();
        if (texto == null || texto.isBlank()) {
            return lista;
        }
        for (String linea : texto.split("\\R")) {
            int i = linea.indexOf('|');
            String nombre = (i < 0 ? linea : linea.substring(i + 1)).trim();
            if (nombre.isEmpty()) {
                continue;
            }
            int cant = 1;
            if (i > 0) {
                try {
                    cant = Math.max(1, Integer.parseInt(linea.substring(0, i).trim()));
                } catch (NumberFormatException e) {
                    cant = 1;
                }
            }
            lista.add(new Pieza(cant, nombre));
        }
        return lista;
    }

    /** Arma el texto a guardar a partir de lo que llega del formulario, limpiando lo inválido. */
    public static String escribir(List<String> cantidades, List<String> nombres) {
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (int i = 0; nombres != null && i < nombres.size() && n < MAX_PIEZAS; i++) {
            String nombre = nombres.get(i) == null ? "" : nombres.get(i).replace('|', '/').replaceAll("\\s+", " ").trim();
            if (nombre.isEmpty()) {
                continue;
            }
            if (nombre.length() > 120) {
                nombre = nombre.substring(0, 120);
            }
            int cant = 1;
            try {
                cant = Integer.parseInt(cantidades.get(i).trim());
            } catch (RuntimeException e) {
                cant = 1;
            }
            cant = Math.min(Math.max(cant, 1), 9999);
            sb.append(cant).append('|').append(nombre).append('\n');
            n++;
        }
        String r = sb.toString().trim();
        if (r.length() > 4000) {
            throw new IllegalArgumentException("La lista de piezas es demasiado larga.");
        }
        return r.isEmpty() ? null : r;
    }
}
