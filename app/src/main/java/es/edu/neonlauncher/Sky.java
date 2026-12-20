package es.edu.neonlauncher;

/** Salida y puesta del sol calculadas en el propio coche (no necesita internet). */
final class Sky {
    private Sky() { }

    /** Devuelve {salida, puesta} en milisegundos para el día de 'now'. */
    static long[] sunTimes(double lat, double lon, long now) {
        double jd = now / 86400000.0 + 2440587.5;
        double n = Math.round(jd - 2451545.0 + 0.0008);
        double jStar = n - lon / 360.0;
        double m = (357.5291 + 0.98560028 * jStar) % 360.0;
        double mr = Math.toRadians(m);
        double c = 1.9148 * Math.sin(mr) + 0.02 * Math.sin(2 * mr) + 0.0003 * Math.sin(3 * mr);
        double lam = Math.toRadians((m + c + 180 + 102.9372) % 360.0);
        double jTransit = 2451545.0 + jStar + 0.0053 * Math.sin(mr) - 0.0069 * Math.sin(2 * lam);
        double sinD = Math.sin(lam) * Math.sin(Math.toRadians(23.44));
        double cosD = Math.cos(Math.asin(sinD));
        double phi = Math.toRadians(lat);
        double cosW = (Math.sin(Math.toRadians(-0.833)) - Math.sin(phi) * sinD) / (Math.cos(phi) * cosD);
        cosW = Math.max(-1, Math.min(1, cosW));
        double w = Math.toDegrees(Math.acos(cosW));
        double rise = jTransit - w / 360.0, set = jTransit + w / 360.0;
        return new long[]{(long) ((rise - 2440587.5) * 86400000.0), (long) ((set - 2440587.5) * 86400000.0)};
    }
}
