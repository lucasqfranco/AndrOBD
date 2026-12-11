package com.fr3ts0n.ecu.gui.androbd;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;

/**
 * RecyclerView adapter for the 2-column Material cards on the modern Dashboard tab.
 */
public class DashboardAdapter extends RecyclerView.Adapter<DashboardAdapter.ViewHolder>
{
    private final Context context;
    private final List<DashboardCardItem> items = new ArrayList<>();

    public DashboardAdapter(Context context)
    {
        this.context = context;
    }

    public void updateItems(List<DashboardCardItem> newItems)
    {
        items.clear();
        if (newItems != null)
        {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType)
    {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_dashboard_card, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position)
    {
        DashboardCardItem item = items.get(position);
        holder.tvTitle.setText(item.title);
        holder.tvValue.setText(item.value);
        holder.tvUnit.setText(item.unit);

        if (item.tag != null && !item.tag.isEmpty())
        {
            holder.tvTag.setVisibility(View.VISIBLE);
            holder.tvTag.setText(item.tag);
        }
        else
        {
            holder.tvTag.setVisibility(View.GONE);
        }

        if (item.highlighted)
        {
            holder.card.setStrokeWidth(Math.round(2f * context.getResources().getDisplayMetrics().density));
            holder.card.setStrokeColor(ContextCompat.getColor(context, R.color.dashboard_highlight_stroke));
        }
        else
        {
            holder.card.setStrokeWidth(Math.round(1f * context.getResources().getDisplayMetrics().density));
            holder.card.setStrokeColor(ContextCompat.getColor(context, R.color.dashboard_default_stroke));
        }

        holder.tvValue.setAlpha(item.active ? 1.0f : 0.45f);
    }

    @Override
    public int getItemCount()
    {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder
    {
        final MaterialCardView card;
        final TextView tvTitle;
        final TextView tvValue;
        final TextView tvUnit;
        final TextView tvTag;

        ViewHolder(@NonNull View itemView)
        {
            super(itemView);
            card = (MaterialCardView) itemView;
            tvTitle = itemView.findViewById(R.id.tv_dash_card_title);
            tvValue = itemView.findViewById(R.id.tv_dash_card_value);
            tvUnit = itemView.findViewById(R.id.tv_dash_card_unit);
            tvTag = itemView.findViewById(R.id.tv_dash_card_tag);
        }
    }
}
