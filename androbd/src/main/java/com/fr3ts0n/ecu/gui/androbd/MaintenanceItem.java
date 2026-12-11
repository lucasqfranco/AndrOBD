package com.fr3ts0n.ecu.gui.androbd;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.UUID;

/**
 * Model representing a vehicle maintenance schedule item.
 */
public class MaintenanceItem
{
    public static final double DUE_SOON_KM = 1000.0;
    public static final long DUE_SOON_DAYS = 30L;
    private static final long MILLIS_PER_DAY = 24L * 60L * 60L * 1000L;

    public enum Status
    {
        OVERDUE(0),
        DUE_SOON(1),
        OK(2);

        public final int sortOrder;

        Status(int sortOrder)
        {
            this.sortOrder = sortOrder;
        }
    }

    private String id;
    private String name;
    private String notes;
    private Integer intervalKm;
    private Integer intervalMonths;
    private double lastServiceKm;
    private long lastServiceDateMillis;

    public MaintenanceItem(
            String id,
            String name,
            String notes,
            Integer intervalKm,
            Integer intervalMonths,
            double lastServiceKm,
            long lastServiceDateMillis)
    {
        this.id = (id != null && !id.trim().isEmpty()) ? id : UUID.randomUUID().toString();
        this.name = name != null ? name : "";
        this.notes = notes != null ? notes : "";
        this.intervalKm = (intervalKm != null && intervalKm > 0) ? intervalKm : null;
        this.intervalMonths = (intervalMonths != null && intervalMonths > 0) ? intervalMonths : null;
        this.lastServiceKm = Math.max(0.0, lastServiceKm);
        this.lastServiceDateMillis = lastServiceDateMillis;
    }

    public String getId()
    {
        return id;
    }

    public String getName()
    {
        return name;
    }

    public void setName(String name)
    {
        this.name = name != null ? name : "";
    }

    public String getNotes()
    {
        return notes;
    }

    public void setNotes(String notes)
    {
        this.notes = notes != null ? notes : "";
    }

    public Integer getIntervalKm()
    {
        return intervalKm;
    }

    public void setIntervalKm(Integer intervalKm)
    {
        this.intervalKm = (intervalKm != null && intervalKm > 0) ? intervalKm : null;
    }

    public Integer getIntervalMonths()
    {
        return intervalMonths;
    }

    public void setIntervalMonths(Integer intervalMonths)
    {
        this.intervalMonths = (intervalMonths != null && intervalMonths > 0) ? intervalMonths : null;
    }

    public double getLastServiceKm()
    {
        return lastServiceKm;
    }

    public void setLastServiceKm(double lastServiceKm)
    {
        this.lastServiceKm = Math.max(0.0, lastServiceKm);
    }

    public long getLastServiceDateMillis()
    {
        return lastServiceDateMillis;
    }

    public void setLastServiceDateMillis(long lastServiceDateMillis)
    {
        this.lastServiceDateMillis = lastServiceDateMillis;
    }

    /**
     * Remaining kilometers until next service (negative if overdue), or null if no km interval is set.
     */
    public Double getRemainingKm(double currentOdometerKm)
    {
        if (intervalKm == null || intervalKm <= 0)
        {
            return null;
        }
        double nextServiceKm = lastServiceKm + intervalKm;
        return nextServiceKm - currentOdometerKm;
    }

    /**
     * Remaining days until next service (negative if overdue), or null if no month interval is set.
     */
    public Long getRemainingDays(long nowMillis)
    {
        if (intervalMonths == null || intervalMonths <= 0 || lastServiceDateMillis <= 0L)
        {
            return null;
        }
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(lastServiceDateMillis);
        cal.add(Calendar.MONTH, intervalMonths);
        long diffMillis = cal.getTimeInMillis() - nowMillis;
        return diffMillis / MILLIS_PER_DAY;
    }

    /**
     * Computes status based on current odometer and current date.
     */
    public Status getStatus(double currentOdometerKm, long nowMillis)
    {
        Double remKm = getRemainingKm(currentOdometerKm);
        Long remDays = getRemainingDays(nowMillis);

        if ((remKm != null && remKm <= 0.0) || (remDays != null && remDays <= 0L))
        {
            return Status.OVERDUE;
        }
        if ((remKm != null && remKm < DUE_SOON_KM) || (remDays != null && remDays < DUE_SOON_DAYS))
        {
            return Status.DUE_SOON;
        }
        return Status.OK;
    }

    /**
     * Updates last service date to now and last service km to current odometer.
     */
    public void markServiceDone(double currentOdometerKm, long nowMillis)
    {
        this.lastServiceKm = Math.max(0.0, currentOdometerKm);
        this.lastServiceDateMillis = nowMillis;
    }

    public JSONObject toJson() throws JSONException
    {
        JSONObject obj = new JSONObject();
        obj.put("id", id);
        obj.put("name", name);
        obj.put("notes", notes);
        if (intervalKm != null)
        {
            obj.put("intervalKm", intervalKm);
        }
        if (intervalMonths != null)
        {
            obj.put("intervalMonths", intervalMonths);
        }
        obj.put("lastServiceKm", lastServiceKm);
        obj.put("lastServiceDateMillis", lastServiceDateMillis);
        return obj;
    }

    public static MaintenanceItem fromJson(JSONObject obj)
    {
        String id = obj.optString("id", UUID.randomUUID().toString());
        String name = obj.optString("name", "");
        String notes = obj.optString("notes", "");
        Integer intervalKm = obj.has("intervalKm") && !obj.isNull("intervalKm")
                ? obj.optInt("intervalKm", 0)
                : null;
        Integer intervalMonths = obj.has("intervalMonths") && !obj.isNull("intervalMonths")
                ? obj.optInt("intervalMonths", 0)
                : null;
        double lastServiceKm = obj.optDouble("lastServiceKm", 0.0);
        long lastServiceDateMillis = obj.optLong("lastServiceDateMillis", System.currentTimeMillis());
        return new MaintenanceItem(id, name, notes, intervalKm, intervalMonths, lastServiceKm, lastServiceDateMillis);
    }
}
