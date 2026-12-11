package com.fr3ts0n.ecu.gui.androbd;

import android.content.Context;

import com.fr3ts0n.ecu.EcuDataPv;
import com.fr3ts0n.pvs.PvList;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Dynamically maps live OBD PIDs from ObdProt.PidPvs to critical dashboard cards
 * and extracts odometer / speed telemetry for the maintenance tracker.
 */
public class ObdPidMapper
{
    public enum FuelProfile
    {
        ALL,
        PETROL,
        CNG
    }

    public enum OdometerSource
    {
        MANUAL,
        ECU_PID,
        GPS,
        SPEED_ESTIMATED
    }

    private static final int PID_ENGINE_LOAD = 0x04;
    private static final int PID_ENGINE_LOAD_ABS = 0x43;
    private static final int PID_COOLANT_TEMP = 0x05;
    private static final int PID_STFT_B1 = 0x06;
    private static final int PID_LTFT_B1 = 0x07;
    private static final int PID_STFT_B2 = 0x08;
    private static final int PID_LTFT_B2 = 0x09;
    private static final int PID_RPM = 0x0C;
    private static final int PID_SPEED = 0x0D;
    private static final int PID_TIMING_ADVANCE = 0x0E;
    private static final int PID_O2_B1S1 = 0x14;
    private static final int PID_O2_WR_B1S1 = 0x24;
    private static final int PID_O2_WR_S1 = 0x34;
    private static final int PID_ECU_VOLTAGE = 0x42;
    private static final int PID_EQUIV_RATIO = 0x44;
    private static final int PID_ODOMETER = 0xA6;

    private static final long MIN_DT_MS = 100L;
    private static final long MAX_DT_MS = 5000L;

    private long lastSpeedSampleMs = 0L;
    private double sessionEstimatedKm = 0.0;
    private double sessionGpsKm = 0.0;
    private OdometerSource lastOdometerSource = OdometerSource.MANUAL;

    public double getSessionEstimatedKm()
    {
        return sessionEstimatedKm;
    }

    public double getSessionGpsKm()
    {
        return sessionGpsKm;
    }

    public OdometerSource getLastOdometerSource()
    {
        return lastOdometerSource;
    }

    public void recordGpsDistance(double deltaKm)
    {
        if (deltaKm > 0.0 && !Double.isNaN(deltaKm) && !Double.isInfinite(deltaKm))
        {
            sessionGpsKm += deltaKm;
            lastOdometerSource = OdometerSource.GPS;
        }
    }

    public void resetSessionTracking()
    {
        lastSpeedSampleMs = 0L;
        sessionEstimatedKm = 0.0;
        sessionGpsKm = 0.0;
    }

    /**
     * Builds the list of critical dashboard cards for the selected profile.
     */
    public List<DashboardCardItem> buildDashboardCards(
            Context context,
            PvList pidPvs,
            FuelProfile profile)
    {
        return buildDashboardCards(context, pidPvs, null, profile, false);
    }

    /**
     * Builds the list of critical dashboard cards for the selected profile, appending
     * integrated GPS telemetry cards when GPS is active.
     */
    public List<DashboardCardItem> buildDashboardCards(
            Context context,
            PvList pidPvs,
            PvList pluginPvs,
            FuelProfile profile,
            boolean gpsActive)
    {
        List<DashboardCardItem> cards = new ArrayList<>();

        DashboardCardItem rpm = createCard(
                "rpm",
                context.getString(R.string.dash_pid_rpm),
                findPid(pidPvs, new int[]{PID_RPM}, new String[]{"engine_speed"}, new String[]{"rpm", "revoluc"}),
                "RPM",
                false,
                null);

        DashboardCardItem speed = createCard(
                "speed",
                context.getString(R.string.dash_pid_speed),
                findPid(pidPvs, new int[]{PID_SPEED}, new String[]{"vehicle_speed"}, new String[]{"speed", "velocidad"}),
                "km/h",
                false,
                null);

        DashboardCardItem coolant = createCard(
                "coolant",
                context.getString(R.string.dash_pid_coolant),
                findPid(pidPvs, new int[]{PID_COOLANT_TEMP}, new String[]{"engine_coolant_temperature"}, new String[]{"coolant", "refrigerante"}),
                "°C",
                profile == FuelProfile.CNG,
                profile == FuelProfile.CNG ? context.getString(R.string.dash_tag_cng_key) : null);

        DashboardCardItem load = createCard(
                "load",
                context.getString(R.string.dash_pid_load),
                findPid(pidPvs, new int[]{PID_ENGINE_LOAD, PID_ENGINE_LOAD_ABS}, new String[]{"engine_load_calculated", "engine_load"}, new String[]{"load", "carga"}),
                "%",
                false,
                null);

        DashboardCardItem voltage = createCard(
                "voltage",
                context.getString(R.string.dash_pid_voltage),
                findVoltagePid(pidPvs),
                "V",
                false,
                null);

        DashboardCardItem timing = createCard(
                "timing",
                context.getString(R.string.dash_pid_timing),
                findPid(pidPvs, new int[]{PID_TIMING_ADVANCE}, new String[]{"ignition_timing_advance"}, new String[]{"timing advance", "avance"}),
                "°",
                profile == FuelProfile.CNG || profile == FuelProfile.PETROL,
                profile == FuelProfile.CNG
                        ? context.getString(R.string.dash_tag_ignition)
                        : (profile == FuelProfile.PETROL ? context.getString(R.string.dash_tag_ignition) : null));

        DashboardCardItem lambda = createCard(
                "lambda",
                context.getString(R.string.dash_pid_lambda),
                findLambdaPid(pidPvs),
                "λ/V",
                profile == FuelProfile.CNG || profile == FuelProfile.PETROL,
                (profile == FuelProfile.CNG || profile == FuelProfile.PETROL)
                        ? context.getString(R.string.dash_tag_mixture)
                        : null);

        DashboardCardItem stft = createCard(
                "stft",
                context.getString(R.string.dash_pid_stft),
                findPid(pidPvs, new int[]{PID_STFT_B1, PID_STFT_B2}, new String[]{"fuel_trim_short"}, new String[]{"short term fuel", "stft", "corto plazo"}),
                "%",
                profile == FuelProfile.CNG || profile == FuelProfile.PETROL,
                (profile == FuelProfile.CNG || profile == FuelProfile.PETROL)
                        ? context.getString(R.string.dash_tag_mixture)
                        : null);

        DashboardCardItem ltft = createCard(
                "ltft",
                context.getString(R.string.dash_pid_ltft),
                findPid(pidPvs, new int[]{PID_LTFT_B1, PID_LTFT_B2}, new String[]{"fuel_trim_long"}, new String[]{"long term fuel", "ltft", "largo plazo"}),
                "%",
                profile == FuelProfile.CNG || profile == FuelProfile.PETROL,
                (profile == FuelProfile.CNG || profile == FuelProfile.PETROL)
                        ? context.getString(R.string.dash_tag_mixture)
                        : null);

        if (profile == FuelProfile.CNG)
        {
            // Prioritize mixture, ignition, and coolant temp (critical for CNG)
            cards.add(timing);
            cards.add(stft);
            cards.add(ltft);
            cards.add(lambda);
            cards.add(coolant);
            cards.add(rpm);
            cards.add(voltage);
            cards.add(load);
        }
        else if (profile == FuelProfile.PETROL)
        {
            // Prioritize fuel trims, lambda, ignition, and core driving metrics
            cards.add(stft);
            cards.add(ltft);
            cards.add(lambda);
            cards.add(timing);
            cards.add(rpm);
            cards.add(speed);
            cards.add(coolant);
            cards.add(load);
            cards.add(voltage);
        }
        else
        {
            // ALL profile: standard complete grid
            cards.add(rpm);
            cards.add(speed);
            cards.add(coolant);
            cards.add(load);
            cards.add(voltage);
            cards.add(timing);
            cards.add(lambda);
            cards.add(stft);
            cards.add(ltft);
        }

        if (gpsActive && pluginPvs != null)
        {
            cards.add(createCard(
                    "gps_speed",
                    context.getString(R.string.gps_field_speed),
                    findPluginPv(pluginPvs, NativeGpsProvider.GpsField.GPS_SPEED.name()),
                    "km/h",
                    false,
                    "GPS"));
            cards.add(createCard(
                    "gps_altitude",
                    context.getString(R.string.gps_field_altitude),
                    findPluginPv(pluginPvs, NativeGpsProvider.GpsField.GPS_ALTITUDE.name()),
                    "m",
                    false,
                    "GPS"));
            cards.add(createCard(
                    "gps_distance",
                    context.getString(R.string.gps_field_distance),
                    findPluginPv(pluginPvs, NativeGpsProvider.GpsField.GPS_DISTANCE.name()),
                    "km",
                    false,
                    "GPS"));
        }

        return cards;
    }

    private EcuDataPv findPluginPv(PvList pluginPvs, String mnemonic)
    {
        if (pluginPvs == null || mnemonic == null) return null;
        Object obj = pluginPvs.get(mnemonic);
        return (obj instanceof EcuDataPv) ? (EcuDataPv) obj : null;
    }

    /**
     * Reads ECU odometer (PID 0xA6) if available, otherwise integrates vehicle speed (km/h * dt)
     * to estimate session distance and update the repository.
     *
     * @return true if the odometer value changed
     */
    public boolean updateOdometerFromTelemetry(
            PvList pidPvs,
            MaintenanceRepository repository,
            long nowMillis,
            boolean gpsActive)
    {
        if (pidPvs == null || repository == null)
        {
            return false;
        }

        // 1. Try ECU total odometer (PID 0xA6 or mnemonic/description containing "odometer")
        EcuDataPv odoPv = findPid(pidPvs, new int[]{PID_ODOMETER}, new String[]{"odometer"}, new String[]{"odometer", "odómetro"});
        Double ecuOdo = extractNumericValue(odoPv);
        if (ecuOdo != null && ecuOdo > 0.0)
        {
            lastOdometerSource = OdometerSource.ECU_PID;
            lastSpeedSampleMs = nowMillis;
            return repository.updateOdometerFromEcu(ecuOdo);
        }

        // If native GPS is actively measuring real distance, skip OBD speed integration
        if (gpsActive)
        {
            lastSpeedSampleMs = nowMillis;
            return false;
        }

        // 2. Fallback: integrate Vehicle Speed (PID 0x0D)
        EcuDataPv speedPv = findPid(pidPvs, new int[]{PID_SPEED}, new String[]{"vehicle_speed"}, new String[]{"speed", "velocidad"});
        Double speedKmh = extractNumericValue(speedPv);
        if (speedKmh == null || speedKmh < 0.0 || speedKmh > 350.0)
        {
            return false;
        }

        if (lastSpeedSampleMs == 0L)
        {
            lastSpeedSampleMs = nowMillis;
            return false;
        }

        long dtMs = nowMillis - lastSpeedSampleMs;
        lastSpeedSampleMs = nowMillis;

        if (dtMs < MIN_DT_MS || dtMs > MAX_DT_MS || speedKmh < 1.0)
        {
            return false;
        }

        double deltaKm = speedKmh * (dtMs / 3600000.0);
        if (deltaKm > 0.0)
        {
            sessionEstimatedKm += deltaKm;
            lastOdometerSource = OdometerSource.SPEED_ESTIMATED;
            repository.addEstimatedDistanceKm(deltaKm);
            return true;
        }
        return false;
    }

    private DashboardCardItem createCard(
            String key,
            String title,
            EcuDataPv pv,
            String defaultUnit,
            boolean highlighted,
            String tag)
    {
        if (pv == null || pv.get(EcuDataPv.FID_VALUE) == null)
        {
            return new DashboardCardItem(key, title, "--", defaultUnit, false, highlighted, tag);
        }

        String formattedValue = formatPvValue(pv);
        Object unitsObj = pv.get(EcuDataPv.FID_UNITS);
        String unit = (unitsObj != null && !String.valueOf(unitsObj).trim().isEmpty())
                ? String.valueOf(unitsObj).trim()
                : defaultUnit;

        return new DashboardCardItem(key, title, formattedValue, unit, true, highlighted, tag);
    }

    private String formatPvValue(EcuDataPv pv)
    {
        Object valObj = pv.get(EcuDataPv.FID_VALUE);
        if (valObj == null)
        {
            return "--";
        }
        if (valObj instanceof Number)
        {
            double num = ((Number) valObj).doubleValue();
            Object fmtObj = pv.get(EcuDataPv.FID_FORMAT);
            if (fmtObj != null)
            {
                String fmt = String.valueOf(fmtObj);
                try
                {
                    return String.format(Locale.getDefault(), fmt, num);
                }
                catch (Exception ignored)
                {
                    // fallback below
                }
            }
            if (Math.abs(num - Math.rint(num)) < 0.01)
            {
                return String.format(Locale.getDefault(), "%.0f", num);
            }
            return String.format(Locale.getDefault(), "%.1f", num);
        }
        return String.valueOf(valObj);
    }

    private Double extractNumericValue(EcuDataPv pv)
    {
        if (pv == null)
        {
            return null;
        }
        Object val = pv.get(EcuDataPv.FID_VALUE);
        if (val instanceof Number)
        {
            return ((Number) val).doubleValue();
        }
        if (val != null)
        {
            try
            {
                return Double.parseDouble(String.valueOf(val).trim().replace(',', '.'));
            }
            catch (NumberFormatException ignored)
            {
                return null;
            }
        }
        return null;
    }

    private EcuDataPv findVoltagePid(PvList pidPvs)
    {
        if (pidPvs == null) return null;
        // Prefer exact PID 0x42 (ECU voltage)
        EcuDataPv exact = findPid(pidPvs, new int[]{PID_ECU_VOLTAGE}, new String[]{"ecu_voltage", "battery_voltage"}, null);
        if (exact != null) return exact;

        // Fallback: any voltage PID that is NOT an O2 sensor
        for (Object obj : pidPvs.values())
        {
            if (!(obj instanceof EcuDataPv)) continue;
            EcuDataPv pv = (EcuDataPv) obj;
            String text = getSearchableText(pv);
            if ((text.contains("voltage") || text.contains("voltaje") || text.contains("battery"))
                    && !text.contains("o2") && !text.contains("oxygen") && !text.contains("lambda"))
            {
                return pv;
            }
        }
        return null;
    }

    private EcuDataPv findLambdaPid(PvList pidPvs)
    {
        if (pidPvs == null) return null;
        // Prefer wideband lambda or O2 B1S1 or commanded equivalence ratio
        EcuDataPv exact = findPid(
                pidPvs,
                new int[]{PID_O2_WR_B1S1, PID_O2_WR_S1, PID_O2_B1S1, PID_EQUIV_RATIO},
                new String[]{"o2_wr_lambda_b1s1", "o2_wr_lambda_s1", "o2_sensor_voltage_b1s1", "equiv_ratio_commanded"},
                new String[]{"lambda", "o2 sensor b1s1", "sonda"});
        return exact;
    }

    private EcuDataPv findPid(
            PvList pidPvs,
            int[] pidCodes,
            String[] mnemonicHints,
            String[] descHints)
    {
        if (pidPvs == null || pidPvs.isEmpty())
        {
            return null;
        }

        // Pass 1: Match by exact mnemonic hint (most specific when a PID has multiple sub-fields)
        if (mnemonicHints != null)
        {
            for (String hint : mnemonicHints)
            {
                for (Object obj : pidPvs.values())
                {
                    if (!(obj instanceof EcuDataPv)) continue;
                    EcuDataPv pv = (EcuDataPv) obj;
                    Object mnem = pv.get(EcuDataPv.FID_MNEMONIC);
                    if (mnem != null && String.valueOf(mnem).toLowerCase(Locale.US).contains(hint))
                    {
                        return pv;
                    }
                }
            }
        }

        // Pass 2: Match by PID integer code
        if (pidCodes != null)
        {
            for (int targetPid : pidCodes)
            {
                for (Object obj : pidPvs.values())
                {
                    if (!(obj instanceof EcuDataPv)) continue;
                    EcuDataPv pv = (EcuDataPv) obj;
                    Object pidObj = pv.get(EcuDataPv.FID_PID);
                    if (pidObj instanceof Number && ((Number) pidObj).intValue() == targetPid)
                    {
                        return pv;
                    }
                }
            }
        }

        // Pass 3: Match by description text
        if (descHints != null)
        {
            for (String hint : descHints)
            {
                for (Object obj : pidPvs.values())
                {
                    if (!(obj instanceof EcuDataPv)) continue;
                    EcuDataPv pv = (EcuDataPv) obj;
                    if (getSearchableText(pv).contains(hint))
                    {
                        return pv;
                    }
                }
            }
        }

        return null;
    }

    private String getSearchableText(EcuDataPv pv)
    {
        StringBuilder sb = new StringBuilder();
        Object mnem = pv.get(EcuDataPv.FID_MNEMONIC);
        Object desc = pv.get(EcuDataPv.FID_DESCRIPT);
        if (mnem != null) sb.append(mnem).append(' ');
        if (desc != null) sb.append(desc);
        return sb.toString().toLowerCase(Locale.US);
    }
}
