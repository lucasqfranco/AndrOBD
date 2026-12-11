package com.fr3ts0n.ecu.gui.androbd;

import android.app.DatePickerDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.DatePicker;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.text.DateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Material dialogs for creating/editing MaintenanceItem records and updating the odometer.
 */
public final class MaintenanceDialogs
{
    public interface OnDataChanged
    {
        void onChanged();
    }

    private MaintenanceDialogs()
    {
    }

    public static void showUpdateOdometerDialog(
            final Context context,
            final MaintenanceRepository repository,
            final OnDataChanged callback)
    {
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_update_odometer, null);
        final TextInputEditText etOdometer = view.findViewById(R.id.et_odometer_km);
        etOdometer.setText(String.format(Locale.US, "%.0f", repository.getCurrentOdometerKm()));
        if (etOdometer.getText() != null)
        {
            etOdometer.setSelection(etOdometer.getText().length());
        }

        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.maint_odometer_dialog_title)
                .setView(view)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener()
                {
                    @Override
                    public void onClick(DialogInterface dialog, int which)
                    {
                        String raw = etOdometer.getText() != null
                                ? etOdometer.getText().toString().trim().replace(',', '.')
                                : "";
                        try
                        {
                            double km = Double.parseDouble(raw);
                            if (km >= 0.0)
                            {
                                repository.setCurrentOdometerKm(km);
                                if (callback != null) callback.onChanged();
                            }
                        }
                        catch (NumberFormatException ignored)
                        {
                            // ignore invalid input
                        }
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    public static void showAddOrEditDialog(
            final Context context,
            final MaintenanceRepository repository,
            final MaintenanceItem existing,
            final OnDataChanged callback)
    {
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_maintenance_item, null);
        final TextInputEditText etName = view.findViewById(R.id.et_maint_name);
        final TextInputEditText etNotes = view.findViewById(R.id.et_maint_notes);
        final TextInputEditText etIntervalKm = view.findViewById(R.id.et_maint_interval_km);
        final TextInputEditText etIntervalMonths = view.findViewById(R.id.et_maint_interval_months);
        final TextInputEditText etLastKm = view.findViewById(R.id.et_maint_last_km);
        final MaterialButton btnPickDate = view.findViewById(R.id.btn_maint_pick_date);

        final DateFormat dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM);
        final long[] selectedDateMillis = new long[]{
                existing != null ? existing.getLastServiceDateMillis() : System.currentTimeMillis()
        };

        if (existing != null)
        {
            etName.setText(existing.getName());
            etNotes.setText(existing.getNotes());
            if (existing.getIntervalKm() != null)
            {
                etIntervalKm.setText(String.valueOf(existing.getIntervalKm()));
            }
            if (existing.getIntervalMonths() != null)
            {
                etIntervalMonths.setText(String.valueOf(existing.getIntervalMonths()));
            }
            etLastKm.setText(String.format(Locale.US, "%.0f", existing.getLastServiceKm()));
        }
        else
        {
            etLastKm.setText(String.format(Locale.US, "%.0f", repository.getCurrentOdometerKm()));
        }

        btnPickDate.setText(context.getString(
                R.string.maint_field_last_date,
                dateFormat.format(new Date(selectedDateMillis[0]))));

        btnPickDate.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                Calendar cal = Calendar.getInstance();
                cal.setTimeInMillis(selectedDateMillis[0]);
                new DatePickerDialog(
                        context,
                        new DatePickerDialog.OnDateSetListener()
                        {
                            @Override
                            public void onDateSet(DatePicker picker, int year, int month, int dayOfMonth)
                            {
                                Calendar picked = Calendar.getInstance();
                                picked.set(year, month, dayOfMonth, 12, 0, 0);
                                selectedDateMillis[0] = picked.getTimeInMillis();
                                btnPickDate.setText(context.getString(
                                        R.string.maint_field_last_date,
                                        dateFormat.format(new Date(selectedDateMillis[0]))));
                            }
                        },
                        cal.get(Calendar.YEAR),
                        cal.get(Calendar.MONTH),
                        cal.get(Calendar.DAY_OF_MONTH)
                ).show();
            }
        });

        final AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setTitle(existing != null ? R.string.maint_edit_title : R.string.maint_add_title)
                .setView(view)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();

        dialog.setOnShowListener(new DialogInterface.OnShowListener()
        {
            @Override
            public void onShow(DialogInterface d)
            {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        String name = getTrimmedText(etName);
                        if (name.isEmpty())
                        {
                            Toast.makeText(context, R.string.maint_name_required, Toast.LENGTH_SHORT).show();
                            return;
                        }
                        String notes = getTrimmedText(etNotes);
                        Integer intervalKm = parseOptionalInt(getTrimmedText(etIntervalKm));
                        Integer intervalMonths = parseOptionalInt(getTrimmedText(etIntervalMonths));
                        double lastKm = parseDoubleOrDefault(
                                getTrimmedText(etLastKm),
                                repository.getCurrentOdometerKm());

                        if (existing != null)
                        {
                            existing.setName(name);
                            existing.setNotes(notes);
                            existing.setIntervalKm(intervalKm);
                            existing.setIntervalMonths(intervalMonths);
                            existing.setLastServiceKm(lastKm);
                            existing.setLastServiceDateMillis(selectedDateMillis[0]);
                            repository.updateItem(existing);
                        }
                        else
                        {
                            MaintenanceItem newItem = new MaintenanceItem(
                                    null,
                                    name,
                                    notes,
                                    intervalKm,
                                    intervalMonths,
                                    lastKm,
                                    selectedDateMillis[0]);
                            repository.addItem(newItem);
                        }

                        if (callback != null) callback.onChanged();
                        dialog.dismiss();
                    }
                });
            }
        });

        dialog.show();
    }

    public static void showDeleteConfirmDialog(
            final Context context,
            final MaintenanceRepository repository,
            final MaintenanceItem item,
            final OnDataChanged callback)
    {
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.maint_delete)
                .setMessage(context.getString(R.string.maint_delete_confirm, item.getName()))
                .setPositiveButton(R.string.maint_delete, new DialogInterface.OnClickListener()
                {
                    @Override
                    public void onClick(DialogInterface dialog, int which)
                    {
                        repository.deleteItem(item.getId());
                        if (callback != null) callback.onChanged();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static String getTrimmedText(TextInputEditText editText)
    {
        return editText.getText() != null ? editText.getText().toString().trim() : "";
    }

    private static Integer parseOptionalInt(String raw)
    {
        if (raw == null || raw.isEmpty()) return null;
        try
        {
            int val = Integer.parseInt(raw);
            return val > 0 ? val : null;
        }
        catch (NumberFormatException ignored)
        {
            return null;
        }
    }

    private static double parseDoubleOrDefault(String raw, double fallback)
    {
        if (raw == null || raw.isEmpty()) return fallback;
        try
        {
            return Math.max(0.0, Double.parseDouble(raw.replace(',', '.')));
        }
        catch (NumberFormatException ignored)
        {
            return fallback;
        }
    }
}
