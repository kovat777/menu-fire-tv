package com.jose.prisma;

import java.util.Calendar;

/** Estilos de color de Prisma. Colores vivos pensados para verse bien proyectados. */
final class Palette {

    final String name;
    final int base;      // color de fondo
    final int[] orbs;    // tres luces que flotan en el fondo
    final int accent;    // color principal (foco, detalles)
    final int accent2;   // color secundario

    private Palette(String name, int base, int[] orbs, int accent, int accent2) {
        this.name = name;
        this.base = base;
        this.orbs = orbs;
        this.accent = accent;
        this.accent2 = accent2;
    }

    static final Palette[] ALL = {
            new Palette("Neón", 0xFF07040F,
                    new int[]{0xFFFF2BD6, 0xFF00E5FF, 0xFF7C3AED}, 0xFF00E5FF, 0xFFFF2BD6),
            new Palette("Aurora", 0xFF02100C,
                    new int[]{0xFF00FFA3, 0xFF7B61FF, 0xFF00B3FF}, 0xFF00FFA3, 0xFF7B61FF),
            new Palette("Atardecer", 0xFF140505,
                    new int[]{0xFFFF6B00, 0xFFFF2E63, 0xFFFFC93C}, 0xFFFFB020, 0xFFFF2E63),
            new Palette("Océano", 0xFF020A14,
                    new int[]{0xFF0091FF, 0xFF00F0C8, 0xFF3D5AFE}, 0xFF00F0C8, 0xFF0091FF),
            new Palette("Galaxia", 0xFF06030F,
                    new int[]{0xFF8A2BE2, 0xFFFF4D9D, 0xFF2D9CFF}, 0xFFB388FF, 0xFFFF4D9D),
            new Palette("Lima", 0xFF060C02,
                    new int[]{0xFFB6FF00, 0xFF00FF85, 0xFFFFE600}, 0xFFB6FF00, 0xFFFFE600),
    };

    /** Índice -1 = automático según la hora del día. */
    static Palette get(int index) {
        if (index >= 0 && index < ALL.length) return ALL[index];
        return auto();
    }

    static Palette auto() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (h < 6) return ALL[4];   // madrugada: Galaxia
        if (h < 11) return ALL[3];  // mañana: Océano
        if (h < 16) return ALL[1];  // tarde: Aurora
        if (h < 19) return ALL[2];  // atardecer
        return ALL[0];              // noche: Neón
    }
}
