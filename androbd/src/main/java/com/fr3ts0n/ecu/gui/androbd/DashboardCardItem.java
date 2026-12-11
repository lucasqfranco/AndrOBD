package com.fr3ts0n.ecu.gui.androbd;

/**
 * UI model for a single live telemetry card in the modern Dashboard tab.
 */
public class DashboardCardItem
{
    public final String key;
    public final String title;
    public final String value;
    public final String unit;
    public final boolean active;
    public final boolean highlighted;
    public final String tag;

    public DashboardCardItem(
            String key,
            String title,
            String value,
            String unit,
            boolean active,
            boolean highlighted,
            String tag)
    {
        this.key = key;
        this.title = title;
        this.value = value;
        this.unit = unit;
        this.active = active;
        this.highlighted = highlighted;
        this.tag = tag;
    }
}
