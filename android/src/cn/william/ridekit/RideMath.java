package cn.william.ridekit;

/** Platform independent GPS validation. Distances in metres, time in monotonic ms. */
public final class RideMath {
    private boolean hasAnchor;
    private double lat, lon;
    private long time, lastSeen;
    public double distance, speed;
    public void resetAnchor() { hasAnchor = false; speed = 0; }
    public static double metres(double a, double b, double c, double d) {
        double p = Math.toRadians(c-a), q = Math.toRadians(d-b);
        double h = Math.sin(p/2)*Math.sin(p/2) + Math.cos(Math.toRadians(a))*Math.cos(Math.toRadians(c))*Math.sin(q/2)*Math.sin(q/2);
        return 6371000 * 2 * Math.atan2(Math.sqrt(h), Math.sqrt(Math.max(0, 1-h)));
    }
    public boolean accept(double a, double b, float accuracy, long fixTime, long now, float reportedSpeed) {
        if (!Double.isFinite(a) || !Double.isFinite(b) || Math.abs(a)>90 || Math.abs(b)>180 || !Float.isFinite(accuracy) || accuracy < 0 || accuracy>30 || now-fixTime>10000 || now<fixTime) return false;
        if (hasAnchor && fixTime<=lastSeen) return false;
        if (!hasAnchor || fixTime-time>20000) { lat=a;lon=b;time=fixTime;lastSeen=fixTime;hasAnchor=true;speed=0;return true; }
        double gap=metres(lat,lon,a,b), dt=(fixTime-time)/1000.0;
        if (gap/dt>33.33 || (Float.isFinite(reportedSpeed) && reportedSpeed>33.33)) return false;
        double s=(Float.isFinite(reportedSpeed) && reportedSpeed>=0) ? reportedSpeed : gap/dt;
        speed = s<0.8 ? 0 : s*3.6;
        lastSeen=fixTime;
        if (s<0.8 || gap>=3) {
            if (s>=0.8) distance+=gap;
            lat=a;lon=b;time=fixTime;
        }
        return true;
    }
}
