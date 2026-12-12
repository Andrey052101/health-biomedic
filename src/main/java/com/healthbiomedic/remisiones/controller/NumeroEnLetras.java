package com.healthbiomedic.remisiones.controller;

/**
 * Convierte un valor en pesos a letras, como se escribe en una cuenta de cobro.
 *   22134000 -> "VEINTIDÓS MILLONES CIENTO TREINTA Y CUATRO MIL PESOS M/CTE"
 *    1000000 -> "UN MILLÓN DE PESOS M/CTE"
 */
final class NumeroEnLetras {

    private static final String[] HASTA_29 = {
            "CERO", "UN", "DOS", "TRES", "CUATRO", "CINCO", "SEIS", "SIETE", "OCHO", "NUEVE",
            "DIEZ", "ONCE", "DOCE", "TRECE", "CATORCE", "QUINCE", "DIECISÉIS", "DIECISIETE", "DIECIOCHO", "DIECINUEVE",
            "VEINTE", "VEINTIÚN", "VEINTIDÓS", "VEINTITRÉS", "VEINTICUATRO", "VEINTICINCO", "VEINTISÉIS",
            "VEINTISIETE", "VEINTIOCHO", "VEINTINUEVE"};

    private static final String[] DECENAS = {
            "", "", "", "TREINTA", "CUARENTA", "CINCUENTA", "SESENTA", "SETENTA", "OCHENTA", "NOVENTA"};

    private static final String[] CENTENAS = {
            "", "CIENTO", "DOSCIENTOS", "TRESCIENTOS", "CUATROCIENTOS", "QUINIENTOS",
            "SEISCIENTOS", "SETECIENTOS", "OCHOCIENTOS", "NOVECIENTOS"};

    private NumeroEnLetras() { }

    /** Valor redondeado a pesos, en letras y con "PESOS M/CTE". */
    static String pesos(double valor) {
        long n = Math.round(Math.abs(valor));
        if (n == 1) {
            return "UN PESO M/CTE";
        }
        String letras = letras(n);
        // "UN MILLÓN DE PESOS", "DOS MILLONES DE PESOS" (cuando termina exactamente en millones)
        boolean de = n >= 1_000_000 && n % 1_000_000 == 0;
        return letras + (de ? " DE" : "") + " PESOS M/CTE";
    }

    static String letras(long n) {
        if (n == 0) {
            return "CERO";
        }
        StringBuilder sb = new StringBuilder();

        long milesDeMillon = n / 1_000_000_000L;
        long millones = (n / 1_000_000L) % 1_000;
        long miles = (n / 1_000L) % 1_000;
        long resto = n % 1_000;

        long totalMillones = milesDeMillon * 1_000 + millones;
        if (totalMillones > 0) {
            sb.append(totalMillones == 1 ? "UN MILLÓN" : hastaMillon(totalMillones) + " MILLONES");
        }
        if (miles > 0) {
            agregar(sb, miles == 1 ? "MIL" : menorMil(miles) + " MIL");
        }
        if (resto > 0) {
            agregar(sb, menorMil(resto));
        }
        return sb.toString();
    }

    /** Para la cantidad de millones (puede pasar de mil: "MIL DOSCIENTOS MILLONES"). */
    private static String hastaMillon(long n) {
        long miles = n / 1_000;
        long resto = n % 1_000;
        StringBuilder sb = new StringBuilder();
        if (miles > 0) {
            sb.append(miles == 1 ? "MIL" : menorMil(miles) + " MIL");
        }
        if (resto > 0) {
            agregar(sb, menorMil(resto));
        }
        return sb.toString();
    }

    private static String menorMil(long n) {
        if (n == 100) {
            return "CIEN";
        }
        int c = (int) (n / 100);
        int d = (int) (n % 100);
        StringBuilder sb = new StringBuilder(CENTENAS[c]);
        if (d > 0) {
            agregar(sb, menorCien(d));
        }
        return sb.toString();
    }

    private static String menorCien(int n) {
        if (n < 30) {
            return HASTA_29[n];
        }
        int u = n % 10;
        return DECENAS[n / 10] + (u > 0 ? " Y " + HASTA_29[u] : "");
    }

    private static void agregar(StringBuilder sb, String parte) {
        if (sb.length() > 0) {
            sb.append(' ');
        }
        sb.append(parte);
    }
}
