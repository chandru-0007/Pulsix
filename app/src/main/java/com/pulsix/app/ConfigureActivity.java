package com.pulsix.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class ConfigureActivity extends AppCompatActivity implements LiveKeyEventBus.Listener {

    public static final String EXTRA_INITIAL_TAB = "extra_initial_tab";
    public static final String EXTRA_FOCUS_BUTTON = "extra_focus_button";

    public static final int TAB_BUTTONS = 0;
    public static final int TAB_CALIBRATE = 1;
    public static final int TAB_SAFETY = 2;

    private static final long[] TAP_SPEED_OPTIONS_MS = {250L, 350L, 450L, 600L};
    private static final long[] LONG_PRESS_OPTIONS_MS = {400L, 550L, 750L, 1000L};

    private static final int COLOR_PRIMARY = Color.parseColor("#F5F5F7");
    private static final int COLOR_SECONDARY = Color.parseColor("#9A9AA0");
    private static final int COLOR_DIM = Color.parseColor("#6E6E73");
    private static final int COLOR_ACTIVE_GREEN = Color.parseColor("#34C759");
    private static final int COLOR_CAUTION_AMBER = Color.parseColor("#FF9F0A");
    private static final int COLOR_BLACK = Color.parseColor("#000000");

    private PulsixSettings settings;
    private WiredAudioMonitor audioMonitor;
    private PulsixMediaController mediaController;

    private ScrollView scrollView;
    private View tabButtonsContainer;
    private View tabCalibrateContainer;
    private View tabSafetyContainer;

    private TextView tabButtonsPill;
    private TextView tabCalibratePill;
    private TextView tabSafetyPill;

    private TextView studioDeviceCalloutText;
    private View schematicVolUpBtn;
    private View schematicPlayBtn;
    private View schematicVolDownBtn;
    private View schematicVolUpDot;
    private View schematicPlayDot;
    private View schematicVolDownDot;

    private TextView focusedButtonTitle;
    private TextView focusedButtonHelper;
    private LinearLayout focusedButtonRowsContainer;

    private View dedicatedMediaContent;
    private TextView dedicatedExpandChevron;
    private LinearLayout dedicatedMediaRowsContainer;
    private boolean dedicatedExpanded = false;

    private TextView keyEventLog;
    private TextView calibrationStatusText;

    private SwitchCompat requireWiredSwitch;
    private SwitchCompat preserveCallsSwitch;
    private SwitchCompat allowSharedChipSwitch;
    private TextView tapSpeedValueText;
    private TextView longPressSpeedValueText;

    private Button saveButton;
    private boolean hasPendingChanges = false;

    private LogicalButton selectedButton = LogicalButton.PLAY_PAUSE;
    private final List<GestureRowHolder> dedicatedRowHolders = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean updatingSwitches = false;

    private final Runnable calibrationTimeoutRunnable = () -> {
        if (LiveKeyEventBus.isCapturingForCalibration()) {
            LiveKeyEventBus.setCalibrationMode(LiveKeyEventBus.CalibrationMode.NONE);
            updateCalibrationStatusText();
            keyEventLog.setText("> Calibration timed out.\n> Tap a calibration button and press a key within 12s.");
        }
    };

    private static final class GestureRowHolder {
        final LogicalButton button;
        final PressGesture gesture;
        final TextView valueView;

        GestureRowHolder(LogicalButton button, PressGesture gesture, TextView valueView) {
            this.button = button;
            this.gesture = gesture;
            this.valueView = valueView;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_configure);

        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(false);
        controller.setAppearanceLightNavigationBars(false);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.configureRoot), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        settings = new PulsixSettings(this);
        audioMonitor = new WiredAudioMonitor(this);
        mediaController = new PulsixMediaController(this);

        scrollView = findViewById(R.id.configureScrollView);
        tabButtonsContainer = findViewById(R.id.tabButtonsContainer);
        tabCalibrateContainer = findViewById(R.id.tabCalibrateContainer);
        tabSafetyContainer = findViewById(R.id.tabSafetyContainer);

        tabButtonsPill = findViewById(R.id.tabButtonsPill);
        tabCalibratePill = findViewById(R.id.tabCalibratePill);
        tabSafetyPill = findViewById(R.id.tabSafetyPill);

        studioDeviceCalloutText = findViewById(R.id.studioDeviceCalloutText);
        schematicVolUpBtn = findViewById(R.id.schematicVolUpBtn);
        schematicPlayBtn = findViewById(R.id.schematicPlayBtn);
        schematicVolDownBtn = findViewById(R.id.schematicVolDownBtn);
        schematicVolUpDot = findViewById(R.id.schematicVolUpDot);
        schematicPlayDot = findViewById(R.id.schematicPlayDot);
        schematicVolDownDot = findViewById(R.id.schematicVolDownDot);

        focusedButtonTitle = findViewById(R.id.focusedButtonTitle);
        focusedButtonHelper = findViewById(R.id.focusedButtonHelper);
        focusedButtonRowsContainer = findViewById(R.id.focusedButtonRowsContainer);

        dedicatedMediaContent = findViewById(R.id.dedicatedMediaContent);
        dedicatedExpandChevron = findViewById(R.id.dedicatedExpandChevron);
        dedicatedMediaRowsContainer = findViewById(R.id.dedicatedMediaRowsContainer);

        keyEventLog = findViewById(R.id.keyEventLog);
        calibrationStatusText = findViewById(R.id.calibrationStatusText);

        requireWiredSwitch = findViewById(R.id.requireWiredSwitch);
        preserveCallsSwitch = findViewById(R.id.preserveCallsSwitch);
        allowSharedChipSwitch = findViewById(R.id.allowSharedChipSwitch);
        tapSpeedValueText = findViewById(R.id.tapSpeedValueText);
        longPressSpeedValueText = findViewById(R.id.longPressSpeedValueText);
        saveButton = findViewById(R.id.saveButton);

        String focusBtnName = getIntent().getStringExtra(EXTRA_FOCUS_BUTTON);
        if (focusBtnName != null) {
            try {
                LogicalButton parsed = LogicalButton.valueOf(focusBtnName);
                if (parsed == LogicalButton.VOLUME_UP
                        || parsed == LogicalButton.VOLUME_DOWN
                        || parsed == LogicalButton.PLAY_PAUSE) {
                    selectedButton = parsed;
                }
            } catch (IllegalArgumentException ignored) {
            }
        }

        buildDedicatedMediaRows();
        bindControls();
        refreshAllUi();
        updateSaveButtonState();

        int initialTab = getIntent().getIntExtra(EXTRA_INITIAL_TAB, TAB_BUTTONS);
        selectTab(initialTab);
    }

    @Override
    protected void onStart() {
        super.onStart();
        LiveKeyEventBus.setListener(this);
        audioMonitor.startMonitoring(wiredConnected -> updateDeviceCallout());
        updateDeviceCallout();
    }

    @Override
    protected void onStop() {
        handler.removeCallbacks(calibrationTimeoutRunnable);
        audioMonitor.stopMonitoring();
        LiveKeyEventBus.setListener(null);
        super.onStop();
    }

    private void markPendingChanges() {
        if (!hasPendingChanges) {
            hasPendingChanges = true;
            updateSaveButtonState();
        }
    }

    private void updateSaveButtonState() {
        saveButton.setAlpha(1.0f);
        if (hasPendingChanges) {
            saveButton.setBackgroundTintList(ColorStateList.valueOf(0xFFFFFFFF));
            saveButton.setTextColor(0xFF000000);
            saveButton.setText("Save Changes");
        } else {
            saveButton.setBackgroundTintList(ColorStateList.valueOf(0xFFAEAEB2));
            saveButton.setTextColor(0xFF0A0A0C);
            saveButton.setText("Save Changes");
        }
    }

    private void selectTab(int tab) {
        tabButtonsContainer.setVisibility(tab == TAB_BUTTONS ? View.VISIBLE : View.GONE);
        tabCalibrateContainer.setVisibility(tab == TAB_CALIBRATE ? View.VISIBLE : View.GONE);
        tabSafetyContainer.setVisibility(tab == TAB_SAFETY ? View.VISIBLE : View.GONE);

        styleTabPill(tabButtonsPill, tab == TAB_BUTTONS);
        styleTabPill(tabCalibratePill, tab == TAB_CALIBRATE);
        styleTabPill(tabSafetyPill, tab == TAB_SAFETY);

        scrollView.post(() -> scrollView.scrollTo(0, 0));
    }

    private void styleTabPill(TextView pill, boolean selected) {
        if (selected) {
            pill.setBackgroundResource(R.drawable.bg_tab_selected);
            pill.setTextColor(COLOR_BLACK);
        } else {
            pill.setBackgroundResource(R.drawable.bg_tab_unselected);
            pill.setTextColor(COLOR_SECONDARY);
        }
    }

    private void selectFocusedButton(LogicalButton button) {
        selectedButton = button;
        refreshFocusedEditor();
        refreshSchematicSelection();
    }

    private void refreshSchematicSelection() {
        boolean volUpSelected = selectedButton == LogicalButton.VOLUME_UP;
        boolean playSelected = selectedButton == LogicalButton.PLAY_PAUSE;
        boolean volDownSelected = selectedButton == LogicalButton.VOLUME_DOWN;

        schematicVolUpBtn.setBackgroundResource(
                volUpSelected ? R.drawable.bg_remote_btn_center : R.drawable.bg_remote_btn);
        schematicPlayBtn.setBackgroundResource(
                playSelected ? R.drawable.bg_remote_btn_center : R.drawable.bg_remote_btn);
        schematicVolDownBtn.setBackgroundResource(
                volDownSelected ? R.drawable.bg_remote_btn_center : R.drawable.bg_remote_btn);

        schematicVolUpDot.setVisibility(volUpSelected ? View.VISIBLE : View.GONE);
        schematicPlayDot.setVisibility(playSelected ? View.VISIBLE : View.GONE);
        schematicVolDownDot.setVisibility(volDownSelected ? View.VISIBLE : View.GONE);
    }

    private void refreshFocusedEditor() {
        if (selectedButton == LogicalButton.VOLUME_UP) {
            focusedButtonTitle.setText("HEADPHONE VOLUME UP (+)");
            focusedButtonHelper.setText("Wired headphone only — phone side Vol+ stays normal");
            focusedButtonHelper.setTextColor(COLOR_ACTIVE_GREEN);
        } else if (selectedButton == LogicalButton.VOLUME_DOWN) {
            focusedButtonTitle.setText("HEADPHONE VOLUME DOWN (−)");
            focusedButtonHelper.setText("Wired headphone only — phone side Vol− stays normal");
            focusedButtonHelper.setTextColor(COLOR_ACTIVE_GREEN);
        } else {
            focusedButtonTitle.setText("PLAY / PAUSE (MIDDLE BUTTON)");
            focusedButtonHelper.setText("Works across 3.5mm & USB-C headsets");
            focusedButtonHelper.setTextColor(COLOR_SECONDARY);
        }

        focusedButtonRowsContainer.removeAllViews();
        PressGesture[] gestures = PressGesture.values();
        for (int i = 0; i < gestures.length; i++) {
            final PressGesture gesture = gestures[i];
            LinearLayout row = createSpaciousRow(gesture.getLabel(), i < gestures.length - 1, valueView -> {
                ButtonAction current = settings.getAction(selectedButton, gesture);
                ButtonActionPickerHelper.showActionPicker(
                        this,
                        selectedButton,
                        gesture,
                        current,
                        (chosen, pkg) -> {
                            settings.setAction(selectedButton, gesture, chosen);
                            settings.setLaunchPackage(selectedButton, gesture, pkg);
                            markPendingChanges();
                            refreshAllUi();
                        }
                );
            });
            TextView valueView = (TextView) row.getChildAt(1);
            styleRowValue(
                    valueView,
                    settings.getAction(selectedButton, gesture),
                    settings.getLaunchPackage(selectedButton, gesture)
            );
            focusedButtonRowsContainer.addView(row);
        }
    }

    private void buildDedicatedMediaRows() {
        dedicatedRowHolders.clear();
        dedicatedMediaRowsContainer.removeAllViews();

        LogicalButton[] buttons = {
                LogicalButton.DEDICATED_NEXT,
                LogicalButton.DEDICATED_NEXT,
                LogicalButton.DEDICATED_PREVIOUS,
                LogicalButton.DEDICATED_PREVIOUS
        };
        PressGesture[] gestures = {
                PressGesture.SINGLE,
                PressGesture.LONG,
                PressGesture.SINGLE,
                PressGesture.LONG
        };

        for (int i = 0; i < buttons.length; i++) {
            final LogicalButton btn = buttons[i];
            final PressGesture g = gestures[i];
            String prefix = btn == LogicalButton.DEDICATED_NEXT ? "Next • " : "Prev • ";
            LinearLayout row = createSpaciousRow(prefix + g.getLabel(), i < buttons.length - 1, valueView ->
                    ButtonActionPickerHelper.showActionPicker(
                            this,
                            btn,
                            g,
                            settings.getAction(btn, g),
                            (chosen, pkg) -> {
                                settings.setAction(btn, g, chosen);
                                settings.setLaunchPackage(btn, g, pkg);
                                markPendingChanges();
                                refreshAllUi();
                            }
                    )
            );
            TextView valueView = (TextView) row.getChildAt(1);
            dedicatedRowHolders.add(new GestureRowHolder(btn, g, valueView));
            dedicatedMediaRowsContainer.addView(row);
        }
    }

    private interface RowClickAction {
        void onClick(TextView valueView);
    }

    private LinearLayout createSpaciousRow(
            String leftLabelText,
            boolean addBottomMargin,
            RowClickAction clickAction
    ) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.bg_row_item);
        row.setClickable(true);
        row.setFocusable(true);
        row.setMinimumHeight(dp(56));
        row.setPadding(dp(16), dp(16), dp(16), dp(16));

        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        if (addBottomMargin) {
            rowParams.bottomMargin = dp(10);
        }
        row.setLayoutParams(rowParams);

        TextView titleView = new TextView(this);
        titleView.setText(leftLabelText);
        titleView.setTextColor(COLOR_PRIMARY);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        titleView.setMaxLines(2);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setPadding(0, 0, dp(8), 0);
        titleView.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.44f
        ));

        TextView valueView = new TextView(this);
        valueView.setGravity(Gravity.END);
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        valueView.setMaxLines(2);
        valueView.setEllipsize(TextUtils.TruncateAt.END);
        valueView.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.56f
        ));

        row.addView(titleView);
        row.addView(valueView);
        row.setOnClickListener(v -> clickAction.onClick(valueView));
        return row;
    }

    private void styleRowValue(TextView valueView, ButtonAction action, String launchPackage) {
        String label = ButtonActionPickerHelper.formatActionLabel(this, action, launchPackage);
        valueView.setText(label + "  ›");
        if (action == ButtonAction.NONE) {
            valueView.setTextColor(COLOR_DIM);
        } else if (action == ButtonAction.SYSTEM_DEFAULT) {
            valueView.setTextColor(COLOR_ACTIVE_GREEN);
        } else {
            valueView.setTextColor(COLOR_PRIMARY);
        }
    }

    private void bindControls() {
        tabButtonsPill.setOnClickListener(v -> selectTab(TAB_BUTTONS));
        tabCalibratePill.setOnClickListener(v -> selectTab(TAB_CALIBRATE));
        tabSafetyPill.setOnClickListener(v -> selectTab(TAB_SAFETY));

        schematicVolUpBtn.setOnClickListener(v -> selectFocusedButton(LogicalButton.VOLUME_UP));
        schematicPlayBtn.setOnClickListener(v -> selectFocusedButton(LogicalButton.PLAY_PAUSE));
        schematicVolDownBtn.setOnClickListener(v -> selectFocusedButton(LogicalButton.VOLUME_DOWN));

        findViewById(R.id.dedicatedHeaderRow).setOnClickListener(v -> {
            dedicatedExpanded = !dedicatedExpanded;
            dedicatedMediaContent.setVisibility(dedicatedExpanded ? View.VISIBLE : View.GONE);
            dedicatedExpandChevron.setText(dedicatedExpanded ? "Hide ⌄" : "Expand ›");
        });

        findViewById(R.id.presetSkipperButton).setOnClickListener(v -> {
            settings.applyMediaSkipperPreset();
            markPendingChanges();
            refreshAllUi();
            Toast.makeText(this, "Track Skipper preset applied", Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.presetNormalButton).setOnClickListener(v -> {
            settings.applyNormalPassThroughPreset();
            markPendingChanges();
            refreshAllUi();
            Toast.makeText(this, "All buttons reset to Phone Normal", Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.requireWiredRow).setOnClickListener(v ->
                requireWiredSwitch.toggle());
        findViewById(R.id.preserveCallsRow).setOnClickListener(v ->
                preserveCallsSwitch.toggle());
        findViewById(R.id.allowSharedChipRow).setOnClickListener(v ->
                handleSharedFallbackToggle(!allowSharedChipSwitch.isChecked()));

        requireWiredSwitch.setOnCheckedChangeListener((btn, checked) -> {
            if (!updatingSwitches) {
                settings.setRequireWiredConnection(checked);
                markPendingChanges();
            }
        });
        preserveCallsSwitch.setOnCheckedChangeListener((btn, checked) -> {
            if (!updatingSwitches) {
                settings.setPreserveDuringCalls(checked);
                markPendingChanges();
            }
        });
        allowSharedChipSwitch.setOnCheckedChangeListener((btn, checked) -> {
            if (updatingSwitches) {
                return;
            }
            if (checked) {
                updatingSwitches = true;
                allowSharedChipSwitch.setChecked(false);
                updatingSwitches = false;
                handleSharedFallbackToggle(true);
            } else {
                settings.setAllowSharedInternalVolumeDevice(false);
                markPendingChanges();
            }
        });

        findViewById(R.id.tapSpeedRow).setOnClickListener(v -> showTimingPicker(true));
        findViewById(R.id.longPressSpeedRow).setOnClickListener(v -> showTimingPicker(false));

        findViewById(R.id.calibrateHeadphoneButton).setOnClickListener(v ->
                startCalibration(LiveKeyEventBus.CalibrationMode.CAPTURE_HEADPHONE));
        findViewById(R.id.protectPhoneVolumeButton).setOnClickListener(v ->
                startCalibration(LiveKeyEventBus.CalibrationMode.CAPTURE_PHONE_BUILTIN));
        findViewById(R.id.resetCalibrationButton).setOnClickListener(v -> {
            settings.clearCalibration();
            markPendingChanges();
            updateCalibrationStatusText();
            Toast.makeText(this, "Device calibration cleared", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.inspectDevicesButton).setOnClickListener(v ->
                showConnectedDevicesDialog());

        findViewById(R.id.testPlayPauseButton).setOnClickListener(v ->
                Toast.makeText(this,
                        mediaController.playPause() ? "Play / Pause sent" : "No player active",
                        Toast.LENGTH_SHORT).show());
        findViewById(R.id.testNextButton).setOnClickListener(v ->
                Toast.makeText(this,
                        mediaController.next() ? "Next track sent" : "No player active",
                        Toast.LENGTH_SHORT).show());
        findViewById(R.id.testPreviousButton).setOnClickListener(v ->
                Toast.makeText(this,
                        mediaController.previous() ? "Previous track sent" : "No player active",
                        Toast.LENGTH_SHORT).show());
        findViewById(R.id.testRepeatSupportButton).setOnClickListener(v ->
                new AlertDialog.Builder(this)
                        .setTitle("Music Player Support")
                        .setMessage(mediaController.getRepeatSupportInfo())
                        .setPositiveButton("OK", null)
                        .show());
        findViewById(R.id.mediaAccessButton).setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
        findViewById(R.id.viewLogsButton).setOnClickListener(v -> showDiagnosticLogs());

        saveButton.setOnClickListener(v -> {
            if (hasPendingChanges) {
                hasPendingChanges = false;
                updateSaveButtonState();
                Toast.makeText(this, "Changes saved", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "All settings up to date", Toast.LENGTH_SHORT).show();
            }
            finish();
        });
        findViewById(R.id.backButton).setOnClickListener(v -> finish());
    }

    private void handleSharedFallbackToggle(boolean enableRequested) {
        if (!enableRequested) {
            updatingSwitches = true;
            allowSharedChipSwitch.setChecked(false);
            updatingSwitches = false;
            settings.setAllowSharedInternalVolumeDevice(false);
            markPendingChanges();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Enable Shared Volume Chip Fallback?")
                .setMessage("Only turn this ON if your phone's hardware routes wired headphone Volume buttons and the phone's side Volume buttons through the exact same driver chip.\n\n"
                        + "When enabled, pressing the phone's side Volume buttons while wired headphones are plugged in will also run your headphone Volume mapping.")
                .setPositiveButton("Enable Fallback", (d, w) -> {
                    updatingSwitches = true;
                    allowSharedChipSwitch.setChecked(true);
                    updatingSwitches = false;
                    settings.setAllowSharedInternalVolumeDevice(true);
                    markPendingChanges();
                })
                .setNegativeButton("Keep Protected", (d, w) -> {
                    updatingSwitches = true;
                    allowSharedChipSwitch.setChecked(false);
                    updatingSwitches = false;
                    settings.setAllowSharedInternalVolumeDevice(false);
                })
                .show();
    }

    private void refreshAllUi() {
        refreshSchematicSelection();
        refreshFocusedEditor();

        for (GestureRowHolder holder : dedicatedRowHolders) {
            styleRowValue(
                    holder.valueView,
                    settings.getAction(holder.button, holder.gesture),
                    settings.getLaunchPackage(holder.button, holder.gesture)
            );
        }

        updatingSwitches = true;
        requireWiredSwitch.setChecked(settings.isRequireWiredConnection());
        preserveCallsSwitch.setChecked(settings.isPreserveDuringCalls());
        allowSharedChipSwitch.setChecked(settings.isAllowSharedInternalVolumeDevice());
        updatingSwitches = false;

        tapSpeedValueText.setText(settings.getDoubleTapWindowMs() + " ms  ›");
        longPressSpeedValueText.setText(settings.getLongPressTimeMs() + " ms  ›");
        updateCalibrationStatusText();
        updateDeviceCallout();
    }

    private void updateDeviceCallout() {
        if (audioMonitor.isWiredAudioConnected()) {
            studioDeviceCalloutText.setText(audioMonitor.describeConnectedWiredDevices());
            studioDeviceCalloutText.setTextColor(COLOR_ACTIVE_GREEN);
        } else {
            studioDeviceCalloutText.setText("WIRED INLINE REMOTE · READY");
            studioDeviceCalloutText.setTextColor(COLOR_SECONDARY);
        }
    }

    private void updateCalibrationStatusText() {
        LiveKeyEventBus.CalibrationMode active = LiveKeyEventBus.getCalibrationMode();
        if (active == LiveKeyEventBus.CalibrationMode.CAPTURE_HEADPHONE) {
            calibrationStatusText.setText("WAITING: Press ANY button on your WIRED HEADSET now...");
            calibrationStatusText.setTextColor(COLOR_CAUTION_AMBER);
            return;
        }
        if (active == LiveKeyEventBus.CalibrationMode.CAPTURE_PHONE_BUILTIN) {
            calibrationStatusText.setText("WAITING: Press your PHONE'S SIDE VOLUME button now...");
            calibrationStatusText.setTextColor(COLOR_CAUTION_AMBER);
            return;
        }

        int headsets = settings.getKnownHeadsetDescriptors().size();
        int protectedPhone = settings.getBlockedPhoneDescriptors().size();
        if (headsets == 0 && protectedPhone == 0) {
            calibrationStatusText.setText("Auto-detection active · 3.5mm & USB-C ready");
            calibrationStatusText.setTextColor(COLOR_ACTIVE_GREEN);
        } else {
            calibrationStatusText.setText(headsets + " wired headset · "
                    + protectedPhone + " protected key");
            calibrationStatusText.setTextColor(COLOR_ACTIVE_GREEN);
        }
    }

    private void startCalibration(LiveKeyEventBus.CalibrationMode mode) {
        handler.removeCallbacks(calibrationTimeoutRunnable);
        LiveKeyEventBus.setCalibrationMode(mode);
        updateCalibrationStatusText();
        if (mode == LiveKeyEventBus.CalibrationMode.CAPTURE_HEADPHONE) {
            keyEventLog.setText("> CALIBRATING HEADSET...\n> Press Play/Pause, Vol+, or Vol- on wired headphones.");
        } else {
            keyEventLog.setText("> LOCKING PHONE SIDE VOLUME...\n> Press the physical Volume Up/Down key on your phone.");
        }
        handler.postDelayed(calibrationTimeoutRunnable, 12000L);
    }

    private void showTimingPicker(boolean isTapWindow) {
        long[] values = isTapWindow ? TAP_SPEED_OPTIONS_MS : LONG_PRESS_OPTIONS_MS;
        String[] labels = new String[values.length];
        long current = isTapWindow ? settings.getDoubleTapWindowMs() : settings.getLongPressTimeMs();
        int checked = 1;

        for (int i = 0; i < values.length; i++) {
            labels[i] = values[i] + " ms";
            if (values[i] == current) {
                checked = i;
            }
        }

        new AlertDialog.Builder(this)
                .setTitle(isTapWindow ? "Multi-Tap Window" : "Long Press Hold")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    if (isTapWindow) {
                        settings.setDoubleTapWindowMs(values[which]);
                    } else {
                        settings.setLongPressTimeMs(values[which]);
                    }
                    markPendingChanges();
                    dialog.dismiss();
                    refreshAllUi();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showConnectedDevicesDialog() {
        StringBuilder sb = new StringBuilder();
        sb.append("AUDIO OUTPUTS:\n");
        List<String> audioList = audioMonitor.getAllConnectedAudioDescriptions();
        if (audioList.isEmpty()) {
            sb.append("  None reported\n");
        } else {
            for (String item : audioList) {
                sb.append("  • ").append(item).append("\n");
            }
        }

        sb.append("\nINPUT KEY DEVICES:\n");
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice dev = InputDevice.getDevice(id);
            InputDeviceSnapshot snap = InputDeviceSnapshot.from(dev);
            if (snap == null || snap.virtualDevice) {
                continue;
            }
            if ((snap.sources & InputDevice.SOURCE_CLASS_BUTTON) == 0) {
                continue;
            }
            sb.append("  • ").append(snap.name)
                    .append(" [id=").append(snap.id)
                    .append(", ext=").append(snap.external)
                    .append(", hook=").append(snap.hasHeadsetHookKey)
                    .append(", pwr=").append(snap.hasPowerKey)
                    .append("]\n");
        }

        Map<String, String> labels = settings.getCalibratedDeviceLabels();
        if (!labels.isEmpty()) {
            sb.append("\nCALIBRATED HEADSETS:\n");
            for (String desc : settings.getKnownHeadsetDescriptors()) {
                sb.append("  • ").append(labels.get(desc)).append("\n");
            }
            sb.append("PROTECTED PHONE DEVICES:\n");
            for (String desc : settings.getBlockedPhoneDescriptors()) {
                sb.append("  • ").append(labels.get(desc)).append("\n");
            }
        }

        new AlertDialog.Builder(this)
                .setTitle("Connected Audio & Key Devices")
                .setMessage(sb.toString())
                .setPositiveButton("OK", null)
                .show();
    }

    private void showDiagnosticLogs() {
        String logs = PulsixDiagnosticLog.get(this);

        TextView textView = new TextView(this);
        textView.setText(logs);
        textView.setTextIsSelectable(true);
        textView.setTextSize(12);
        textView.setPadding(dp(12), dp(12), dp(12), dp(12));

        ScrollView logScroll = new ScrollView(this);
        logScroll.addView(textView);

        new AlertDialog.Builder(this)
                .setTitle("Pulsix Diagnostic Logs")
                .setView(logScroll)
                .setPositiveButton("Copy Logs", (dialog, which) -> {
                    ClipboardManager clipboard =
                            (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(ClipData.newPlainText("Pulsix Logs", logs));
                    }
                    Toast.makeText(this, "Diagnostic logs copied", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Clear Logs", (dialog, which) -> {
                    PulsixDiagnosticLog.clear(this);
                    Toast.makeText(this, "Logs cleared", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    @Override
    public void onKeyInspected(LiveKeyEventBus.InspectionEvent event) {
        if (event == null) {
            return;
        }
        String devName = event.device != null ? event.device.name : "Unknown";
        boolean ext = event.device != null && event.device.external;
        boolean hook = event.device != null && event.device.hasHeadsetHookKey;

        StringBuilder sb = new StringBuilder();
        sb.append("> ").append(HeadphoneDeviceClassifier.describeKeyCode(event.keyCode));
        if (event.triggeredGesture != null && event.triggeredAction != null) {
            sb.append(" • ").append(event.triggeredGesture.getLabel())
                    .append("\n> Action: ").append(event.triggeredAction.getLabel());
        } else {
            sb.append("\n> Verdict: ").append(event.classification.decision);
        }
        sb.append("\n> Device: ").append(devName)
                .append(" (ext=").append(ext).append(", hook=").append(hook).append(")")
                .append("\n> ").append(event.classification.reason);

        keyEventLog.setText(sb.toString());
    }

    @Override
    public void onCalibrationCaptured(
            LiveKeyEventBus.CalibrationMode mode,
            InputDeviceSnapshot device,
            int keyCode
    ) {
        handler.removeCallbacks(calibrationTimeoutRunnable);
        if (device == null || device.descriptor.isEmpty()) {
            keyEventLog.setText("> Could not read hardware descriptor for this button.");
            updateCalibrationStatusText();
            return;
        }

        if (mode == LiveKeyEventBus.CalibrationMode.CAPTURE_HEADPHONE) {
            settings.registerCalibratedHeadset(device.descriptor, device.name);
            keyEventLog.setText("> SAVED WIRED HEADSET:\n> " + device.name
                    + "\n> Key: " + HeadphoneDeviceClassifier.describeKeyCode(keyCode));
            Toast.makeText(this, "Wired headset calibrated: " + device.name, Toast.LENGTH_SHORT).show();
        } else if (mode == LiveKeyEventBus.CalibrationMode.CAPTURE_PHONE_BUILTIN) {
            settings.registerBlockedPhoneDevice(device.descriptor, device.name);
            keyEventLog.setText("> LOCKED PHONE SIDE BUTTON:\n> " + device.name
                    + "\n> Pulsix will never remap this chip.");
            Toast.makeText(this, "Phone side volume locked & protected", Toast.LENGTH_SHORT).show();
        }
        markPendingChanges();
        updateCalibrationStatusText();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int keyCode = event.getKeyCode();
        LogicalButton button = LogicalButton.fromKeyCode(keyCode);
        if (button == null) {
            return super.dispatchKeyEvent(event);
        }

        InputDeviceSnapshot snap = InputDeviceSnapshot.from(InputDevice.getDevice(event.getDeviceId()));

        if (LiveKeyEventBus.isCapturingForCalibration()) {
            if (snap != null && !snap.virtualDevice && snap.id >= 0) {
                if (event.getAction() == KeyEvent.ACTION_UP) {
                    LiveKeyEventBus.CalibrationMode mode = LiveKeyEventBus.getCalibrationMode();
                    LiveKeyEventBus.setCalibrationMode(LiveKeyEventBus.CalibrationMode.NONE);
                    onCalibrationCaptured(mode, snap, keyCode);
                }
                return true;
            }
        }

        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            HeadphoneDeviceClassifier.ClassificationResult result =
                    HeadphoneDeviceClassifier.classify(
                            snap,
                            keyCode,
                            audioMonitor.isWiredAudioConnected(),
                            audioMonitor.isBluetoothAudioConnected(),
                            audioMonitor.isCallOrRingtoneActive(),
                            settings.buildClassifierConfig()
                    );
            onKeyInspected(new LiveKeyEventBus.InspectionEvent(
                    keyCode,
                    snap,
                    result,
                    null,
                    null,
                    false
            ));
        }

        return super.dispatchKeyEvent(event);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
