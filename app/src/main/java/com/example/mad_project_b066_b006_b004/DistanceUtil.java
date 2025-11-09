package com.example.mad_project_b066_b006_b004;

import com.google.android.gms.maps.model.LatLng;

public class DistanceUtil {

    /** Haversine distance in KM between two points */
    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        final double R = 6371.0; // km
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat/2) * Math.sin(dLat/2) +
                Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
                        Math.sin(dLon/2) * Math.sin(dLon/2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
        return R * c;
    }

    /** Distance in KM from point P to segment AB (straight host path) */
    public static double distancePointToSegmentKm(LatLng p, LatLng a, LatLng b) {
        // Convert to simple planar approximation for short distances
        double ax = a.longitude, ay = a.latitude;
        double bx = b.longitude, by = b.latitude;
        double px = p.longitude, py = p.latitude;

        double vx = bx - ax;
        double vy = by - ay;

        double t = ((px - ax) * vx + (py - ay) * vy) / (vx * vx + vy * vy);
        t = Math.max(0, Math.min(1, t));

        double projx = ax + t * vx;
        double projy = ay + t * vy;

        return haversineKm(py, px, projy, projx);
    }
}