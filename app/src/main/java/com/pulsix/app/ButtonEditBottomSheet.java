package com.pulsix.app;

import android.content.Context;
import android.graphics.Color;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.EnumMap;
import java.util.Map;

/**
 * Monochrome Nothing-inspired BottomSheetDialog for editing all 4 press patterns of a
 * single wired headphone button with live "Test Action" preview and "Apply" commit.
 */
public final class ButtonEditBottomSheet {

    public interface OnAppliedListener {
        void onApplied();
    }

    private ButtonEditBottomSheet() {
    }

    public static void show(
            Context context,
            PulsixSettings settings,
            LogicalButton button,
            OnAppliedListener listener
    ) {
        BottomSheetDialog dialog =
                new BottomSheetDialog(context, R.style.ThemeOverlay_Pulsix_BottomSheet);
        View sheetView = LayoutInflater.from(context)
                .inflate(R.layout.bottom_sheet_button_edit, null);
        dialog.setContentView(sheetView);

        TextView titleView = sheetView.findViewById(R.id.sheetTitleText);
        TextView subtitleView = sheetView.findViewById(R.id.sheetSubtitleText);
        TextView testChip = sheetView.findViewById(R.id.sheetTestChip);
        LinearLayout rowsContainer = sheetView.findViewById(R.id.sheetGestureRowsContainer);
        Button applyButton = sheetView.findViewById(R.id.sheetApplyButton);

        titleView.setText(button.getDisplayName());
        subtitleView.setText("Choose actions for each press pattern");

        Map<PressGesture, ButtonAction> stagedActions = new EnumMap<>(PressGesture.class);
        Map<PressGesture, String> stagedPackages = new EnumMap<>(PressGesture.class);
        Map<PressGesture, TextView> rowValueViews = new EnumMap<>(PressGesture.class);

        for (PressGesture gesture : PressGesture.values()) {
            stagedActions.put(gesture, settings.getAction(button, gesture));
            stagedPackages.put(gesture, settings.getLaunchPackage(button, gesture));
        }

        PressGesture[] gestures = PressGesture.values();
        for (int i = 0; i < gestures.length; i++) {
            final PressGesture gesture = gestures[i];
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setClickable(true);
            row.setFocusable(true);
            row.setMinimumHeight(dp(context, 52));
            row.setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12));

            TextView leftLabel = new TextView(context);
            leftLabel.setText(gesture.getLabel());
            leftLabel.setTextColor(Color.parseColor("#F5F5F7"));
            leftLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            leftLabel.setMaxLines(1);
            leftLabel.setEllipsize(TextUtils.TruncateAt.END);
            leftLabel.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.42f
            ));

            TextView rightValue = new TextView(context);
            rightValue.setGravity(Gravity.END);
            rightValue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            rightValue.setMaxLines(2);
            rightValue.setEllipsize(TextUtils.TruncateAt.END);
            rightValue.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.58f
            ));

            row.addView(leftLabel);
            row.addView(rightValue);
            rowValueViews.put(gesture, rightValue);

            updateRowValue(context, rightValue, stagedActions.get(gesture), stagedPackages.get(gesture));

            row.setOnClickListener(v ->
                    ButtonActionPickerHelper.showActionPicker(
                            context,
                            button,
                            gesture,
                            stagedActions.get(gesture),
                            (chosen, pkg) -> {
                                stagedActions.put(gesture, chosen);
                                stagedPackages.put(gesture, pkg != null ? pkg : "");
                                updateRowValue(context, rightValue, chosen, pkg);
                            }
                    )
            );

            rowsContainer.addView(row);

            if (i < gestures.length - 1) {
                View divider = new View(context);
                divider.setBackgroundColor(Color.parseColor("#26262A"));
                LinearLayout.LayoutParams divParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(context, 1)
                );
                divider.setLayoutParams(divParams);
                rowsContainer.addView(divider);
            }
        }

        testChip.setOnClickListener(v -> {
            ButtonAction previewAction = stagedActions.get(PressGesture.SINGLE);
            if (previewAction == ButtonAction.NONE || previewAction == ButtonAction.DO_NOTHING) {
                Toast.makeText(context, "Single press set to " + previewAction.getLabel(),
                        Toast.LENGTH_SHORT).show();
                return;
            }
            if (previewAction == ButtonAction.LAUNCH_APP) {
                String pkg = stagedPackages.get(PressGesture.SINGLE);
                if (pkg == null || pkg.isEmpty()) {
                    Toast.makeText(context, "Pick an app first", Toast.LENGTH_SHORT).show();
                    return;
                }
            }
            ActionExecutor executor = new ActionExecutor(
                    context,
                    null,
                    new PulsixMediaController(context)
            );
            boolean ok = executor.execute(button, PressGesture.SINGLE, previewAction, settings);
            executor.destroy();
            Toast.makeText(
                    context,
                    ok ? "Tested: " + previewAction.getLabel()
                            : "Needs active service or media session for: " + previewAction.getLabel(),
                    Toast.LENGTH_SHORT
            ).show();
        });

        applyButton.setOnClickListener(v -> {
            for (PressGesture gesture : PressGesture.values()) {
                ButtonAction action = stagedActions.get(gesture);
                if (action != null) {
                    settings.setAction(button, gesture, action);
                    settings.setLaunchPackage(button, gesture, stagedPackages.get(gesture));
                }
            }
            dialog.dismiss();
            if (listener != null) {
                listener.onApplied();
            }
            Toast.makeText(context, button.getDisplayName() + " updated", Toast.LENGTH_SHORT).show();
        });

        dialog.show();
    }

    private static void updateRowValue(
            Context context,
            TextView view,
            ButtonAction action,
            String launchPackage
    ) {
        String label = ButtonActionPickerHelper.formatActionLabel(context, action, launchPackage);
        view.setText(label + "  ›");
        if (action == ButtonAction.NONE) {
            view.setTextColor(Color.parseColor("#6E6E73"));
        } else if (action == ButtonAction.SYSTEM_DEFAULT) {
            view.setTextColor(Color.parseColor("#34C759"));
        } else {
            view.setTextColor(Color.parseColor("#F5F5F7"));
        }
    }

    private static int dp(Context context, int value) {
        return Math.max(1, (int) (value * context.getResources().getDisplayMetrics().density));
    }
}

