package com.fr3ts0n.ecu.gui.androbd;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Local JSON repository for vehicle maintenance items and current odometer reading.
 * Stored in app-private storage (Context.getFilesDir()).
 */
public class MaintenanceRepository
{
    private static final String TAG = "MaintenanceRepository";
    private static final Logger log = Logger.getLogger(TAG);
    private static final String FILE_NAME = "maintenance_data.json";
    private static final double DEFAULT_ODOMETER_KM = 120000.0;

    private final Context context;
    private final File storageFile;
    private double currentOdometerKm = DEFAULT_ODOMETER_KM;
    private double pendingEstimatedDeltaKm = 0.0;
    private final List<MaintenanceItem> items = new ArrayList<>();

    public MaintenanceRepository(Context context)
    {
        this.context = context.getApplicationContext();
        this.storageFile = new File(this.context.getFilesDir(), FILE_NAME);
        load();
    }

    public synchronized double getCurrentOdometerKm()
    {
        return currentOdometerKm;
    }

    public synchronized void setCurrentOdometerKm(double odometerKm)
    {
        this.currentOdometerKm = Math.max(0.0, odometerKm);
        this.pendingEstimatedDeltaKm = 0.0;
        save();
    }

    /**
     * Updates odometer from ECU PID 0xA6 if reported value is valid and greater than stored value.
     *
     * @return true if odometer was updated
     */
    public synchronized boolean updateOdometerFromEcu(double ecuOdometerKm)
    {
        if (Double.isNaN(ecuOdometerKm) || Double.isInfinite(ecuOdometerKm) || ecuOdometerKm <= 0.0)
        {
            return false;
        }
        if (Math.abs(ecuOdometerKm - currentOdometerKm) >= 0.5)
        {
            currentOdometerKm = ecuOdometerKm;
            pendingEstimatedDeltaKm = 0.0;
            save();
            return true;
        }
        return false;
    }

    /**
     * Accumulates estimated distance from speed integration (km/h * dt) and persists periodically.
     */
    public synchronized void addEstimatedDistanceKm(double deltaKm)
    {
        if (deltaKm <= 0.0 || Double.isNaN(deltaKm) || Double.isInfinite(deltaKm))
        {
            return;
        }
        currentOdometerKm += deltaKm;
        pendingEstimatedDeltaKm += deltaKm;
        if (pendingEstimatedDeltaKm >= 0.2)
        {
            pendingEstimatedDeltaKm = 0.0;
            save();
        }
    }

    public synchronized void flushPendingChanges()
    {
        if (pendingEstimatedDeltaKm > 0.0)
        {
            pendingEstimatedDeltaKm = 0.0;
            save();
        }
    }

    public synchronized List<MaintenanceItem> getSortedItems(final long nowMillis)
    {
        List<MaintenanceItem> copy = new ArrayList<>(items);
        final double odo = currentOdometerKm;
        Collections.sort(copy, new Comparator<MaintenanceItem>()
        {
            @Override
            public int compare(MaintenanceItem a, MaintenanceItem b)
            {
                MaintenanceItem.Status sa = a.getStatus(odo, nowMillis);
                MaintenanceItem.Status sb = b.getStatus(odo, nowMillis);
                if (sa.sortOrder != sb.sortOrder)
                {
                    return Integer.compare(sa.sortOrder, sb.sortOrder);
                }

                Double kmA = a.getRemainingKm(odo);
                Double kmB = b.getRemainingKm(odo);
                if (kmA != null && kmB != null && Double.compare(kmA, kmB) != 0)
                {
                    return Double.compare(kmA, kmB);
                }

                Long daysA = a.getRemainingDays(nowMillis);
                Long daysB = b.getRemainingDays(nowMillis);
                if (daysA != null && daysB != null && Long.compare(daysA, daysB) != 0)
                {
                    return Long.compare(daysA, daysB);
                }

                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        return copy;
    }

    public synchronized int countByStatus(MaintenanceItem.Status status, long nowMillis)
    {
        int count = 0;
        for (MaintenanceItem item : items)
        {
            if (item.getStatus(currentOdometerKm, nowMillis) == status)
            {
                count++;
            }
        }
        return count;
    }

    public synchronized void addItem(MaintenanceItem item)
    {
        items.add(item);
        save();
    }

    public synchronized void updateItem(MaintenanceItem updated)
    {
        for (int i = 0; i < items.size(); i++)
        {
            if (items.get(i).getId().equals(updated.getId()))
            {
                items.set(i, updated);
                save();
                return;
            }
        }
        items.add(updated);
        save();
    }

    public synchronized void deleteItem(String id)
    {
        for (int i = 0; i < items.size(); i++)
        {
            if (items.get(i).getId().equals(id))
            {
                items.remove(i);
                save();
                return;
            }
        }
    }

    public synchronized void markServiceDone(String id, long nowMillis)
    {
        for (MaintenanceItem item : items)
        {
            if (item.getId().equals(id))
            {
                item.markServiceDone(currentOdometerKm, nowMillis);
                save();
                return;
            }
        }
    }

    /**
     * Serializes the entire maintenance dataset (odometer + items) to pretty JSON for backup.
     */
    public synchronized String exportToJsonString() throws JSONException
    {
        JSONObject root = new JSONObject();
        root.put("currentOdometerKm", currentOdometerKm);
        JSONArray array = new JSONArray();
        for (MaintenanceItem item : items)
        {
            array.put(item.toJson());
        }
        root.put("items", array);
        return root.toString(2);
    }

    /**
     * Restores maintenance dataset (odometer + items) from a JSON backup string.
     *
     * @return number of maintenance items restored
     */
    public synchronized int importFromJsonString(String jsonContent) throws JSONException
    {
        if (jsonContent == null || jsonContent.trim().isEmpty())
        {
            throw new JSONException("Empty backup content");
        }
        JSONObject root = new JSONObject(jsonContent);
        JSONArray array = root.getJSONArray("items");
        List<MaintenanceItem> parsed = new ArrayList<>();
        for (int i = 0; i < array.length(); i++)
        {
            JSONObject obj = array.optJSONObject(i);
            if (obj != null)
            {
                parsed.add(MaintenanceItem.fromJson(obj));
            }
        }
        double importedOdo = root.optDouble("currentOdometerKm", currentOdometerKm);
        if (!Double.isNaN(importedOdo) && !Double.isInfinite(importedOdo) && importedOdo >= 0.0)
        {
            currentOdometerKm = importedOdo;
        }
        pendingEstimatedDeltaKm = 0.0;
        items.clear();
        items.addAll(parsed);
        save();
        return items.size();
    }

    private synchronized void load()
    {
        items.clear();
        if (!storageFile.exists())
        {
            seedDefaultItems();
            save();
            return;
        }

        try (FileInputStream fis = new FileInputStream(storageFile);
             InputStreamReader isr = new InputStreamReader(fis, StandardCharsets.UTF_8);
             BufferedReader reader = new BufferedReader(isr))
        {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null)
            {
                sb.append(line);
            }
            JSONObject root = new JSONObject(sb.toString());
            currentOdometerKm = root.optDouble("currentOdometerKm", DEFAULT_ODOMETER_KM);
            JSONArray array = root.optJSONArray("items");
            if (array != null)
            {
                for (int i = 0; i < array.length(); i++)
                {
                    JSONObject obj = array.optJSONObject(i);
                    if (obj != null)
                    {
                        items.add(MaintenanceItem.fromJson(obj));
                    }
                }
            }
        }
        catch (IOException | JSONException ex)
        {
            log.log(Level.WARNING, "Failed to load maintenance data, seeding defaults", ex);
            seedDefaultItems();
            save();
        }
    }

    private synchronized void save()
    {
        JSONObject root = new JSONObject();
        try
        {
            root.put("currentOdometerKm", currentOdometerKm);
            JSONArray array = new JSONArray();
            for (MaintenanceItem item : items)
            {
                array.put(item.toJson());
            }
            root.put("items", array);

            try (FileOutputStream fos = new FileOutputStream(storageFile))
            {
                fos.write(root.toString(2).getBytes(StandardCharsets.UTF_8));
                fos.flush();
            }
        }
        catch (IOException | JSONException ex)
        {
            log.log(Level.WARNING, "Failed to save maintenance data", ex);
        }
    }

    private void seedDefaultItems()
    {
        currentOdometerKm = DEFAULT_ODOMETER_KM;
        long now = System.currentTimeMillis();

        items.add(new MaintenanceItem(
                null,
                context.getString(R.string.maint_default_oil),
                context.getString(R.string.maint_default_oil_notes),
                10000,
                12,
                currentOdometerKm - 9200.0,
                monthsAgo(now, 8)));

        items.add(new MaintenanceItem(
                null,
                context.getString(R.string.maint_default_air_filter),
                context.getString(R.string.maint_default_air_filter_notes),
                15000,
                12,
                currentOdometerKm - 6000.0,
                monthsAgo(now, 5)));

        items.add(new MaintenanceItem(
                null,
                context.getString(R.string.maint_default_spark_plugs),
                context.getString(R.string.maint_default_spark_plugs_notes),
                30000,
                24,
                currentOdometerKm - 18000.0,
                monthsAgo(now, 12)));

        items.add(new MaintenanceItem(
                null,
                context.getString(R.string.maint_default_timing_belt),
                context.getString(R.string.maint_default_timing_belt_notes),
                60000,
                48,
                currentOdometerKm - 35000.0,
                monthsAgo(now, 24)));

        items.add(new MaintenanceItem(
                null,
                context.getString(R.string.maint_default_cng_inspection),
                context.getString(R.string.maint_default_cng_inspection_notes),
                null,
                12,
                currentOdometerKm,
                monthsAgo(now, 11)));
    }

    private static long monthsAgo(long nowMillis, int months)
    {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(nowMillis);
        cal.add(Calendar.MONTH, -months);
        return cal.getTimeInMillis();
    }
}
