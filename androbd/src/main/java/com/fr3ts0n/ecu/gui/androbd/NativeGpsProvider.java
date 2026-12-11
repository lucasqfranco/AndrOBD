package com.fr3ts0n.ecu.gui.androbd;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Native integrated GPS provider adapted from fr3ts0n's AndrOBD-Plugin GpsProvider.
 * Uses Android's native LocationManager (no external dependencies) to publish live
 * GPS speed, altitude, coordinates, bearing and real trip distance into AndrOBD's
 * live data stream (mPluginPvs / CSV) and feed real distance to MaintenanceRepository.
 */
public class NativeGpsProvider implements LocationListener
{
    public static final String PREF_GPS_ENABLED = "gps_enabled";

    private static final Logger log = Logger.getLogger(NativeGpsProvider.class.getName());
    private static final long MIN_TIME_MS = 1000L;
    private static final float MIN_DISTANCE_M = 2.0f;
    private static final float MAX_ACCEPTABLE_ACCURACY_M = 50.0f;
    private static final float MIN_DELTA_METERS = 2.0f;
    private static final float MAX_DELTA_METERS = 500.0f;

    public interface Callback
    {
        void onGpsDataList(String csvHeader);
        void onGpsDataUpdate(String mnemonic, String value);
        void onGpsDistanceDelta(double deltaKm, double totalSessionKm);
    }

    public enum GpsField
    {
        GPS_SPEED(R.string.gps_field_speed, "km/h", 0, 250),
        GPS_ALTITUDE(R.string.gps_field_altitude, "m", -100, 6000),
        GPS_DISTANCE(R.string.gps_field_distance, "km", 0, 10000),
        GPS_BEARING(R.string.gps_field_bearing, "°", 0, 360),
        GPS_LATITUDE(R.string.gps_field_latitude, "°", -90, 90),
        GPS_LONGITUDE(R.string.gps_field_longitude, "°", -180, 180);

        public final int labelRes;
        public final String units;
        public final double min;
        public final double max;

        GpsField(int labelRes, String units, double min, double max)
        {
            this.labelRes = labelRes;
            this.units = units;
            this.min = min;
            this.max = max;
        }

        public static String toCsv(Context context)
        {
            StringBuilder sb = new StringBuilder();
            for (GpsField field : values())
            {
                sb.append(field.name()).append(';');
                sb.append(context.getString(field.labelRes)).append(';');
                sb.append(field.min).append(';');
                sb.append(field.max).append(';');
                sb.append(field.units).append('\n');
            }
            return sb.toString();
        }
    }

    private final Context context;
    private final Callback callback;
    private LocationManager locationManager;
    private boolean running = false;
    private boolean headerPublished = false;
    private Location lastValidLocation = null;
    private double sessionDistanceKm = 0.0;

    public NativeGpsProvider(Context context, Callback callback)
    {
        this.context = context.getApplicationContext();
        this.callback = callback;
        this.locationManager = (LocationManager) this.context.getSystemService(Context.LOCATION_SERVICE);
    }

    public boolean isRunning()
    {
        return running;
    }

    public double getSessionDistanceKm()
    {
        return sessionDistanceKm;
    }

    public static boolean hasLocationPermission(Context context)
    {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public boolean start()
    {
        if (running)
        {
            return true;
        }
        boolean hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        if (locationManager == null || (!hasFine && !hasCoarse))
        {
            log.warning("Cannot start NativeGpsProvider: missing LocationManager or permission");
            return false;
        }

        boolean registered = false;
        try
        {
            if (hasFine && locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER))
            {
                locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        MIN_TIME_MS,
                        MIN_DISTANCE_M,
                        this);
                registered = true;
            }
        }
        catch (SecurityException | IllegalArgumentException ex)
        {
            log.log(Level.WARNING, "GPS_PROVIDER registration failed", ex);
        }

        try
        {
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
            {
                locationManager.requestLocationUpdates(
                        LocationManager.NETWORK_PROVIDER,
                        MIN_TIME_MS * 2,
                        MIN_DISTANCE_M * 2,
                        this);
                registered = true;
            }
        }
        catch (SecurityException | IllegalArgumentException ex)
        {
            log.log(Level.WARNING, "NETWORK_PROVIDER registration failed", ex);
        }

        if (!registered && hasFine)
        {
            // Still try requesting GPS_PROVIDER so updates begin as soon as user turns GPS on
            try
            {
                locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        MIN_TIME_MS,
                        MIN_DISTANCE_M,
                        this);
                registered = true;
            }
            catch (SecurityException | IllegalArgumentException ex)
            {
                log.log(Level.WARNING, "Fallback GPS_PROVIDER registration failed", ex);
            }
        }

        if (registered)
        {
            running = true;
            headerPublished = false;
            lastValidLocation = null;
            publishHeaderIfNeeded();

            // Emit last known location immediately if available
            try
            {
                Location last = hasFine
                        ? locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                        : null;
                if (last == null)
                {
                    last = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
                }
                if (last != null)
                {
                    emitLocationValues(last, false);
                }
            }
            catch (SecurityException | IllegalArgumentException ignored)
            {
                // ignore
            }
        }
        return running;
    }

    public void stop()
    {
        if (!running)
        {
            return;
        }
        running = false;
        if (locationManager != null)
        {
            try
            {
                locationManager.removeUpdates(this);
            }
            catch (Exception ex)
            {
                log.log(Level.WARNING, "Error removing GPS updates", ex);
            }
        }
        lastValidLocation = null;
    }

    private void publishHeaderIfNeeded()
    {
        if (!headerPublished && callback != null)
        {
            headerPublished = true;
            callback.onGpsDataList(GpsField.toCsv(context));
        }
    }

    @Override
    public void onLocationChanged(@NonNull Location location)
    {
        if (!running) return;
        emitLocationValues(location, true);
    }

    private void emitLocationValues(Location location, boolean accumulateDistance)
    {
        if (location == null || callback == null) return;
        publishHeaderIfNeeded();

        // Speed in km/h (Android Location.getSpeed() is in m/s)
        double speedKmh = location.hasSpeed() ? (location.getSpeed() * 3.6) : 0.0;
        double altitudeM = location.hasAltitude() ? location.getAltitude() : 0.0;
        double bearingDeg = location.hasBearing() ? location.getBearing() : 0.0;

        if (accumulateDistance && (!location.hasAccuracy() || location.getAccuracy() <= MAX_ACCEPTABLE_ACCURACY_M))
        {
            if (lastValidLocation != null)
            {
                float meters = lastValidLocation.distanceTo(location);
                if (meters >= MIN_DELTA_METERS && meters <= MAX_DELTA_METERS)
                {
                    double deltaKm = meters / 1000.0;
                    sessionDistanceKm += deltaKm;
                    callback.onGpsDistanceDelta(deltaKm, sessionDistanceKm);
                }
            }
            lastValidLocation = location;
        }

        callback.onGpsDataUpdate(GpsField.GPS_SPEED.name(), String.format(Locale.US, "%.1f", speedKmh));
        callback.onGpsDataUpdate(GpsField.GPS_ALTITUDE.name(), String.format(Locale.US, "%.1f", altitudeM));
        callback.onGpsDataUpdate(GpsField.GPS_DISTANCE.name(), String.format(Locale.US, "%.2f", sessionDistanceKm));
        callback.onGpsDataUpdate(GpsField.GPS_BEARING.name(), String.format(Locale.US, "%.0f", bearingDeg));
        callback.onGpsDataUpdate(GpsField.GPS_LATITUDE.name(), String.format(Locale.US, "%.5f", location.getLatitude()));
        callback.onGpsDataUpdate(GpsField.GPS_LONGITUDE.name(), String.format(Locale.US, "%.5f", location.getLongitude()));
    }

    @Override
    public void onStatusChanged(String provider, int status, Bundle extras)
    {
    }

    @Override
    public void onProviderEnabled(@NonNull String provider)
    {
    }

    @Override
    public void onProviderDisabled(@NonNull String provider)
    {
    }
}
