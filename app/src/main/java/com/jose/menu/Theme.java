package com.jose.menu;

import android.graphics.Color;

import java.util.Calendar;

/** Estilo del menú según la hora del día y la fecha. */
public class Theme {

    public static final int STARS = 0, DUST = 1, SNOW = 2;

    public int[] orbs = new int[3];
    public int base;
    public int accent;
    public int dot;
    public int particles;
    public String greeting;
    public String subline;

    // ---- Paletas de referencia ----
    private static final Palette MIDNIGHT = new Palette(
            new int[]{Color.argb(64, 14, 22, 60), Color.argb(28, 90, 110, 160), Color.argb(36, 40, 24, 70)},
            0xFF030306, 0xFFC9D2E3, 0xFFFFFFFF, STARS);
    private static final Palette DAWN = new Palette(
            new int[]{Color.argb(62, 130, 60, 85), Color.argb(48, 205, 140, 90), Color.argb(40, 60, 50, 115)},
            0xFF070506, 0xFFF0C9A8, 0xFFFFE6CC, DUST);
    private static final Palette DAY = new Palette(
            new int[]{Color.argb(58, 30, 90, 145), Color.argb(42, 40, 140, 150), Color.argb(30, 175, 180, 205)},
            0xFF05070A, 0xFFE3ECF4, 0xFFFFFFFF, DUST);
    private static final Palette SUNSET = new Palette(
            new int[]{Color.argb(66, 175, 72, 38), Color.argb(52, 150, 40, 85), Color.argb(42, 60, 30, 95)},
            0xFF070405, 0xFFF2B880, 0xFFFFD9B0, DUST);
    private static final Palette NIGHT = new Palette(
            new int[]{Color.argb(60, 22, 34, 78), Color.argb(34, 150, 120, 70), Color.argb(40, 64, 28, 70)},
            0xFF040405, 0xFFD4BF94, 0xFFE8D9B5, STARS);

    // hora (decimal) -> paleta; el último repite el primero +24 h para cerrar el ciclo
    private static final float[] HOURS = {2f, 6.5f, 9f, 15.5f, 18.5f, 21.5f, 26f};
    private static final Palette[] PALS = {MIDNIGHT, DAWN, DAY, DAY, SUNSET, NIGHT, MIDNIGHT};

    private static final String[] DAYS = {"", "Domingo", "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado"};

    public static Theme now(String name) {
        Calendar c = Calendar.getInstance();
        float hour = c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f;
        float hh = hour < HOURS[0] ? hour + 24f : hour;

        int i = 0;
        while (i < HOURS.length - 2 && hh >= HOURS[i + 1]) i++;
        float f = (hh - HOURS[i]) / (HOURS[i + 1] - HOURS[i]);
        f = Math.max(0f, Math.min(1f, f));
        f = f * f * (3 - 2 * f); // transición suave
        Palette a = PALS[i], b = PALS[i + 1];

        Theme t = new Theme();
        for (int k = 0; k < 3; k++) t.orbs[k] = lerp(a.orbs[k], b.orbs[k], f);
        t.base = lerp(a.base, b.base, f);
        t.accent = lerp(a.accent, b.accent, f);
        t.dot = lerp(a.dot, b.dot, f);
        t.particles = f < 0.5f ? a.particles : b.particles;

        int h = c.get(Calendar.HOUR_OF_DAY);
        String phase;
        if (h < 5) phase = "Madrugada";
        else if (h < 8) phase = "Amanecer";
        else if (h < 12) phase = "Mañana";
        else if (h < 17) phase = "Tarde";
        else if (h < 20) phase = "Atardecer";
        else phase = "Noche";

        String g = (h >= 5 && h < 12) ? "Buenos días" : (h >= 12 && h < 19) ? "Buenas tardes" : "Buenas noches";

        int dow = c.get(Calendar.DAY_OF_WEEK);
        String extra = "";
        if (dow == Calendar.FRIDAY && h >= 17) extra = "  ·  Empieza el fin de semana";
        else if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) extra = "  ·  Fin de semana";

        // ---- Fechas especiales ----
        int month = c.get(Calendar.MONTH), day = c.get(Calendar.DAY_OF_MONTH);
        if (month == Calendar.DECEMBER && day <= 26) {
            t.particles = SNOW;
            t.dot = 0xFFFFFFFF;
            extra = "  ·  Temporada navideña";
        }
        if (month == Calendar.DECEMBER && (day == 24 || day == 25)) {
            g = day == 24 ? "Feliz Nochebuena" : "Feliz Navidad";
            t.orbs[1] = Color.argb(46, 150, 30, 40);   // rojo vino
            t.accent = 0xFFE5C77F;                      // oro
        } else if ((month == Calendar.DECEMBER && day == 31) || (month == Calendar.JANUARY && day == 1)) {
            g = "Feliz Año Nuevo";
            t.accent = 0xFFE5C77F;
            t.particles = STARS;
            extra = "  ·  Año nuevo";
        } else if (month == Calendar.FEBRUARY && day == 14) {
            g = "Feliz San Valentín";
            t.orbs[0] = Color.argb(60, 140, 30, 70);
            t.accent = 0xFFF2A7B8;
            extra = "";
        } else if (month == Calendar.OCTOBER && day == 31) {
            g = "Feliz Halloween";
            t.orbs[1] = Color.argb(56, 190, 90, 20);
            t.accent = 0xFFF2A04A;
            extra = "";
        }

        t.greeting = (g + ", " + name).toUpperCase();
        t.subline = DAYS[dow] + "  ·  " + phase + extra;
        return t;
    }

    public static int lerp(int c1, int c2, float f) {
        int a = (int) (Color.alpha(c1) + (Color.alpha(c2) - Color.alpha(c1)) * f);
        int r = (int) (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * f);
        int g = (int) (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * f);
        int b = (int) (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * f);
        return Color.argb(a, r, g, b);
    }

    public static int withAlpha(int c, int alpha) {
        return Color.argb(alpha, Color.red(c), Color.green(c), Color.blue(c));
    }

    private static class Palette {
        final int[] orbs;
        final int base, accent, dot, particles;

        Palette(int[] orbs, int base, int accent, int dot, int particles) {
            this.orbs = orbs;
            this.base = base;
            this.accent = accent;
            this.dot = dot;
            this.particles = particles;
        }
    }
}
