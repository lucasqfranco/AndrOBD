package com.fr3ts0n.ecu.gui.androbd;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * RecyclerView adapter for vehicle maintenance items.
 */
public class MaintenanceAdapter extends RecyclerView.Adapter<MaintenanceAdapter.ViewHolder>
{
    public interface Listener
    {
        void onMarkServiceDone(MaintenanceItem item);
        void onEditItem(MaintenanceItem item);
        void onDeleteItem(MaintenanceItem item);
    }

    private final Context context;
    private final Listener listener;
    private final List<MaintenanceItem> items = new ArrayList<>();
    private final DateFormat dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM);
    private double currentOdometerKm = 0.0;

    public MaintenanceAdapter(Context context, Listener listener)
    {
        this.context = context;
        this.listener = listener;
    }

    public void updateData(List<MaintenanceItem> newItems, double odometerKm)
    {
        this.items.clear();
        if (newItems != null)
        {
            this.items.addAll(newItems);
        }
        this.currentOdometerKm = odometerKm;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType)
    {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_maintenance, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position)
    {
        final MaintenanceItem item = items.get(position);
        long now = System.currentTimeMillis();
        MaintenanceItem.Status status = item.getStatus(currentOdometerKm, now);

        holder.tvName.setText(item.getName());

        // Status badge
        int statusTextRes;
        int statusColorRes;
        switch (status)
        {
            case OVERDUE:
                statusTextRes = R.string.maint_status_overdue;
                statusColorRes = R.color.status_overdue;
                break;
            case DUE_SOON:
                statusTextRes = R.string.maint_status_due_soon;
                statusColorRes = R.color.status_due_soon;
                break;
            default:
                statusTextRes = R.string.maint_status_ok;
                statusColorRes = R.color.status_ok;
                break;
        }
        holder.tvStatus.setText(statusTextRes);
        holder.tvStatus.setTextColor(ContextCompat.getColor(context, statusColorRes));

        // Remaining summary
        StringBuilder remainingBuilder = new StringBuilder();
        Double remKm = item.getRemainingKm(currentOdometerKm);
        if (remKm != null)
        {
            if (remKm <= 0.0)
            {
                remainingBuilder.append(context.getString(
                        R.string.maint_overdue_km, Math.round(Math.abs(remKm))));
            }
            else
            {
                remainingBuilder.append(context.getString(
                        R.string.maint_remaining_km, Math.round(remKm)));
            }
        }

        Long remDays = item.getRemainingDays(now);
        if (remDays != null)
        {
            if (remainingBuilder.length() > 0)
            {
                remainingBuilder.append("  •  ");
            }
            if (remDays <= 0L)
            {
                remainingBuilder.append(context.getString(
                        R.string.maint_overdue_days, Math.abs(remDays)));
            }
            else
            {
                remainingBuilder.append(context.getString(
                        R.string.maint_remaining_days, remDays));
            }
        }

        if (remainingBuilder.length() == 0)
        {
            remainingBuilder.append(context.getString(R.string.maint_no_interval));
        }
        holder.tvRemaining.setText(remainingBuilder.toString());

        // Last service line
        String lastDateStr = dateFormat.format(new Date(item.getLastServiceDateMillis()));
        String lastKmStr = String.format(Locale.getDefault(), "%,d km", Math.round(item.getLastServiceKm()));
        holder.tvLastService.setText(context.getString(
                R.string.maint_last_service_format, lastDateStr, lastKmStr));

        // Notes
        if (item.getNotes() != null && !item.getNotes().trim().isEmpty())
        {
            holder.tvNotes.setVisibility(View.VISIBLE);
            holder.tvNotes.setText(item.getNotes());
        }
        else
        {
            holder.tvNotes.setVisibility(View.GONE);
        }

        holder.btnDone.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                if (listener != null) listener.onMarkServiceDone(item);
            }
        });

        holder.btnEdit.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                if (listener != null) listener.onEditItem(item);
            }
        });

        holder.btnDelete.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                if (listener != null) listener.onDeleteItem(item);
            }
        });
    }

    @Override
    public int getItemCount()
    {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder
    {
        final TextView tvName;
        final TextView tvStatus;
        final TextView tvRemaining;
        final TextView tvLastService;
        final TextView tvNotes;
        final MaterialButton btnDone;
        final MaterialButton btnEdit;
        final MaterialButton btnDelete;

        ViewHolder(@NonNull View itemView)
        {
            super(itemView);
            tvName = itemView.findViewById(R.id.tv_maint_name);
            tvStatus = itemView.findViewById(R.id.tv_maint_status);
            tvRemaining = itemView.findViewById(R.id.tv_maint_remaining);
            tvLastService = itemView.findViewById(R.id.tv_maint_last_service);
            tvNotes = itemView.findViewById(R.id.tv_maint_notes);
            btnDone = itemView.findViewById(R.id.btn_maint_done);
            btnEdit = itemView.findViewById(R.id.btn_maint_edit);
            btnDelete = itemView.findViewById(R.id.btn_maint_delete);
        }
    }
}
