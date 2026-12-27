package com.pulsix.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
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
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ConfigureActivity extends AppCompatActivity implements LiveKeyEventBus.Listener {

    public static final String EXTRA_INITIAL_TAB = "extra_initial_tab";
    public static final String EXTRA_FOCUS_BUTTON = "extra_focus_button";

    public static final int TAB_BUTTONS = 0;
    public static final int TAB_CALIBRATE = 1;
    public static final int TAB_SAFETY = 2;

    private static final long[] TAP_SPEED_OPTIONS_MS = {250L, 350L, 450L, 600L};
    private static final long[] LONG_PRESS_OPTIONS_MS = {400L, 550L, 750L, 1000L};

    private static final int COLOR_MINT = Color.parseColor("#00E5A3");
    private static final int COLOR_ACCENT = Color.parseColor("#6C7CFF");
    private static final int COLOR_AMBER = Color.parseColor("#FFB020");
    private static final int COLOR_MUTED = Color.parseColor("#94A3B8");
    private static final int COLOR_DIM = Color.parseColor("#64748B");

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

    private View playCardSection;
    private View volUpCardSection;
    private View volDownCardSection;

    private TextView keyEventLog;
    private TextView calibrationStatusText;

    private LinearLayout playButtonRowsContainer;
    private LinearLayout volUpRowsContainer;
    private LinearLayout volDownRowsContainer;
    private LinearLayout dedicatedMediaRowsContainer;

    private SwitchCompat requireWiredSwitch;
    private SwitchCompat preserveCallsSwitch;
    private SwitchCompat allowSharedChipSwitch;
    private TextView tapSpeedValueText;
    private TextView longPressSpeedValueText;

    private final List<GestureRowHolder> rowHolders = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean updatingSwitches = false;

    private final Runnable calibrationTimeoutRunnable = () -> {
        if (LiveKeyEventBus.isCapturingForCalibration()) {
            LiveKeyEventBus.setCalibrationMode(LiveKeyEventBus.CalibrationMode.NONE);
            updateCalibrationStatusText();
            keyEventLog.setText("> Calibration timed out.\nTap a calibration button and press a key within 12 seconds.");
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

    private static final class AppEntry {
        final String label;
        final String packageName;

        AppEntry(String label, String packageName) {
            this.label = label;
            this.packageName = packageName;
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

        playCardSection = findViewById(R.id.playCardSection);
        volUpCardSection = findViewById(R.id.volUpCardSection);
        volDownCardSection = findViewById(R.id.volDownCardSection);

        keyEventLog = findViewById(R.id.keyEventLog);
        calibrationStatusText = findViewById(R.id.calibrationStatusText);

        playButtonRowsContainer = findViewById(R.id.playButtonRowsContainer);
        volUpRowsContainer = findViewById(R.id.volUpRowsContainer);
        volDownRowsContainer = findViewById(R.id.volDownRowsContainer);
        dedicatedMediaRowsContainer = findViewById(R.id.dedicatedMediaRowsContainer);

        requireWiredSwitch = findViewById(R.id.requireWiredSwitch);
        preserveCallsSwitch = findViewById(R.id.preserveCallsSwitch);
        allowSharedChipSwitch = findViewById(R.id.allowSharedChipSwitch);
        tapSpeedValueText = findViewById(R.id.tapSpeedValueText);
        longPressSpeedValueText = findViewById(R.id.longPressSpeedValueText);

        buildAllGestureRows();
        bindControls();
        refreshAllUi();

        int initialTab = getIntent().getIntExtra(EXTRA_INITIAL_TAB, TAB_BUTTONS);
        selectTab(initialTab);

        String focusBtnName = getIntent().getStringExtra(EXTRA_FOCUS_BUTTON);
        if (focusBtnName != null && initialTab == TAB_BUTTONS) {
            try {
                LogicalButton target = LogicalButton.valueOf(focusBtnName);
                scrollToButtonCard(target);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        LiveKeyEventBus.setListener(this);
    }

    @Override
    protected void onStop() {
        handler.removeCallbacks(calibrationTimeoutRunnable);
        LiveKeyEventBus.setListener(null);
        super.onStop();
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
            pill.setTextColor(Color.WHITE);
        } else {
            pill.setBackgroundResource(R.drawable.bg_tab_unselected);
            pill.setTextColor(COLOR_MUTED);
        }
    }

    private void scrollToButtonCard(LogicalButton button) {
        View targetView;
        if (button == LogicalButton.VOLUME_UP) {
            targetView = volUpCardSection;
        } else if (button == LogicalButton.VOLUME_DOWN) {
            targetView = volDownCardSection;
        } else {
            targetView = playCardSection;
        }
        scrollView.post(() -> scrollView.smoothScrollTo(0, targetView.getTop()));
    }

    private void buildAllGestureRows() {
        rowHolders.clear();
        playButtonRowsContainer.removeAllViews();
        volUpRowsContainer.removeAllViews();
        volDownRowsContainer.removeAllViews();
        dedicatedMediaRowsContainer.removeAllViews();

        for (PressGesture gesture : PressGesture.values()) {
            addGestureRow(playButtonRowsContainer, LogicalButton.PLAY_PAUSE, gesture);
            addGestureRow(volUpRowsContainer, LogicalButton.VOLUME_UP, gesture);
            addGestureRow(volDownRowsContainer, LogicalButton.VOLUME_DOWN, gesture);
        }

        addGestureRow(dedicatedMediaRowsContainer, LogicalButton.DEDICATED_NEXT, PressGesture.SINGLE);
        addGestureRow(dedicatedMediaRowsContainer, LogicalButton.DEDICATED_NEXT, PressGesture.LONG);
        addGestureRow(dedicatedMediaRowsContainer, LogicalButton.DEDICATED_PREVIOUS, PressGesture.SINGLE);
        addGestureRow(dedicatedMediaRowsContainer, LogicalButton.DEDICATED_PREVIOUS, PressGesture.LONG);
    }

    private void addGestureRow(
            LinearLayout container,
            LogicalButton button,
            PressGesture gesture
    ) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.bg_row_item);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        row.setClickable(true);
        row.setFocusable(true);

        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        rowParams.bottomMargin = dp(8);
        row.setLayoutParams(rowParams);

        TextView titleView = new TextView(this);
        String prefix = (button == LogicalButton.DEDICATED_NEXT || button == LogicalButton.DEDICATED_PREVIOUS)
                ? (button == LogicalButton.DEDICATED_NEXT ? "Next • " : "Prev • ")
                : "";
        titleView.setText(prefix + gesture.getLabel());
        titleView.setTextColor(Color.parseColor("#F8FAFC"));
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        titleView.setMaxLines(2);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setPadding(0, 0, dp(8), 0);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                0.42f
        );
        titleView.setLayoutParams(titleParams);

        TextView valueView = new TextView(this);
        valueView.setTextColor(COLOR_ACCENT);
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        valueView.setGravity(Gravity.END);
        valueView.setMaxLines(2);
        valueView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                0.58f
        );
        valueView.setLayoutParams(valueParams);

        row.addView(titleView);
        row.addView(valueView);
        row.setOnClickListener(v -> showActionPicker(button, gesture));

        container.addView(row);
        rowHolders.add(new GestureRowHolder(button, gesture, valueView));
    }

    private void bindControls() {
        tabButtonsPill.setOnClickListener(v -> selectTab(TAB_BUTTONS));
        tabCalibratePill.setOnClickListener(v -> selectTab(TAB_CALIBRATE));
        tabSafetyPill.setOnClickListener(v -> selectTab(TAB_SAFETY));

        findViewById(R.id.jumpVolUpPill).setOnClickListener(v ->
                scrollToButtonCard(LogicalButton.VOLUME_UP));
        findViewById(R.id.jumpPlayPill).setOnClickListener(v ->
                scrollToButtonCard(LogicalButton.PLAY_PAUSE));
        findViewById(R.id.jumpVolDownPill).setOnClickListener(v ->
                scrollToButtonCard(LogicalButton.VOLUME_DOWN));

        findViewById(R.id.presetSkipperButton).setOnClickListener(v -> {
            settings.applyMediaSkipperPreset();
            refreshAllUi();
            Toast.makeText(this, "Track Skipper preset applied", Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.presetNormalButton).setOnClickListener(v -> {
            settings.applyNormalPassThroughPreset();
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
            }
        });
        preserveCallsSwitch.setOnCheckedChangeListener((btn, checked) -> {
            if (!updatingSwitches) {
                settings.setPreserveDuringCalls(checked);
            }
        });
        allowSharedChipSwitch.setOnCheckedChangeListener((btn, checked) -> {
            if (updatingSwitches) {
                return;
            }
            if (checked) {
                // Revert visual toggle until confirmed in dialog.
                updatingSwitches = true;
                allowSharedChipSwitch.setChecked(false);
                updatingSwitches = false;
                handleSharedFallbackToggle(true);
            } else {
                settings.setAllowSharedInternalVolumeDevice(false);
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

        findViewById(R.id.saveButton).setOnClickListener(v -> {
            Toast.makeText(this, "All Pulsix settings saved", Toast.LENGTH_SHORT).show();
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
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Enable Shared Volume Chip Fallback?")
                .setMessage("Only turn this ON if your phone's hardware routes wired headphone Volume buttons and the phone's side Volume buttons through the exact same driver chip.\n\n"
                        + "When enabled, pressing the phone's side Volume buttons while wired headphones are plugged in will also run your headphone Volume mapping. When headphones are unplugged, phone buttons stay normal.")
                .setPositiveButton("Enable Fallback", (d, w) -> {
                    updatingSwitches = true;
                    allowSharedChipSwitch.setChecked(true);
                    updatingSwitches = false;
                    settings.setAllowSharedInternalVolumeDevice(true);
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
        for (GestureRowHolder holder : rowHolders) {
            ButtonAction action = settings.getAction(holder.button, holder.gesture);
            String label = action.getLabel();
            if (action == ButtonAction.LAUNCH_APP) {
                String pkg = settings.getLaunchPackage(holder.button, holder.gesture);
                String appName = resolveAppLabel(pkg);
                label = "App: " + (appName != null ? appName : "Not picked");
            }
            holder.valueView.setText(label + "  ▾");
            if (action == ButtonAction.NONE) {
                holder.valueView.setTextColor(COLOR_DIM);
            } else if (action == ButtonAction.SYSTEM_DEFAULT) {
                holder.valueView.setTextColor(COLOR_MINT);
            } else {
                holder.valueView.setTextColor(COLOR_ACCENT);
            }
        }

        updatingSwitches = true;
        requireWiredSwitch.setChecked(settings.isRequireWiredConnection());
        preserveCallsSwitch.setChecked(settings.isPreserveDuringCalls());
        allowSharedChipSwitch.setChecked(settings.isAllowSharedInternalVolumeDevice());
        updatingSwitches = false;

        tapSpeedValueText.setText(settings.getDoubleTapWindowMs() + " ms  ▾");
        longPressSpeedValueText.setText(settings.getLongPressTimeMs() + " ms  ▾");
        updateCalibrationStatusText();
    }

    private void updateCalibrationStatusText() {
        LiveKeyEventBus.CalibrationMode active = LiveKeyEventBus.getCalibrationMode();
        if (active == LiveKeyEventBus.CalibrationMode.CAPTURE_HEADPHONE) {
            calibrationStatusText.setText("WAITING: Press ANY button on your WIRED HEADPHONE now...");
            calibrationStatusText.setTextColor(COLOR_AMBER);
            return;
        }
        if (active == LiveKeyEventBus.CalibrationMode.CAPTURE_PHONE_BUILTIN) {
            calibrationStatusText.setText("WAITING: Press your PHONE'S OWN SIDE VOLUME button now...");
            calibrationStatusText.setTextColor(COLOR_AMBER);
            return;
        }

        int headsets = settings.getKnownHeadsetDescriptors().size();
        int protectedPhone = settings.getBlockedPhoneDescriptors().size();
        if (headsets == 0 && protectedPhone == 0) {
            calibrationStatusText.setText("Auto-detection active (works out of the box on 3.5mm & USB-C)");
            calibrationStatusText.setTextColor(COLOR_MINT);
        } else {
            calibrationStatusText.setText("Calibrated: " + headsets + " wired headphone(s), "
                    + protectedPhone + " protected phone button(s)");
            calibrationStatusText.setTextColor(COLOR_MINT);
        }
    }

    private void startCalibration(LiveKeyEventBus.CalibrationMode mode) {
        handler.removeCallbacks(calibrationTimeoutRunnable);
        LiveKeyEventBus.setCalibrationMode(mode);
        updateCalibrationStatusText();
        if (mode == LiveKeyEventBus.CalibrationMode.CAPTURE_HEADPHONE) {
            keyEventLog.setText("> CALIBRATING HEADPHONE...\nPress Play/Pause, Vol+, or Vol- on your wired headphones now.");
        } else {
            keyEventLog.setText("> PROTECTING PHONE VOLUME...\nPress the physical Volume Up or Down button on the side of your phone.");
        }
        handler.postDelayed(calibrationTimeoutRunnable, 12000L);
    }

    private void showActionPicker(LogicalButton button, PressGesture gesture) {
        List<ButtonAction> options = ButtonAction.optionsFor(gesture);
        String[] labels = new String[options.size()];
        ButtonAction current = settings.getAction(button, gesture);
        int checkedIndex = 0;

        for (int i = 0; i < options.size(); i++) {
            ButtonAction option = options.get(i);
            labels[i] = option.getLabel();
            if (option == current) {
                checkedIndex = i;
            }
        }

        new AlertDialog.Builder(this)
                .setTitle(button.getDisplayName() + " • " + gesture.getLabel())
                .setSingleChoiceItems(labels, checkedIndex, (dialog, which) -> {
                    ButtonAction chosen = options.get(which);
                    dialog.dismiss();
                    if (chosen == ButtonAction.LAUNCH_APP) {
                        showAppPicker(button, gesture);
                    } else {
                        settings.setAction(button, gesture, chosen);
                        refreshAllUi();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAppPicker(LogicalButton button, PressGesture gesture) {
        PackageManager pm = getPackageManager();
        Intent queryIntent = new Intent(Intent.ACTION_MAIN);
        queryIntent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = pm.queryIntentActivities(queryIntent, 0);

        List<AppEntry> entries = new ArrayList<>();
        for (ResolveInfo info : resolved) {
            if (info.activityInfo == null) {
                continue;
            }
            String pkg = info.activityInfo.packageName;
            if (getPackageName().equals(pkg)) {
                continue;
            }
            CharSequence label = info.loadLabel(pm);
            entries.add(new AppEntry(label != null ? label.toString() : pkg, pkg));
        }

        Collections.sort(entries, Comparator.comparing(a -> a.label.toLowerCase(Locale.getDefault())));
        if (entries.isEmpty()) {
            Toast.makeText(this, "No launchable apps found", Toast.LENGTH_SHORT).show();
            return;
        }

        String[] names = new String[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            names[i] = entries.get(i).label;
        }

        new AlertDialog.Builder(this)
                .setTitle("Select App to Launch")
                .setItems(names, (dialog, which) -> {
                    AppEntry picked = entries.get(which);
                    settings.setAction(button, gesture, ButtonAction.LAUNCH_APP);
                    settings.setLaunchPackage(button, gesture, picked.packageName);
                    refreshAllUi();
                    Toast.makeText(this, "Assigned: " + picked.label, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private String resolveAppLabel(String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            return null;
        }
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString();
        } catch (Exception e) {
            return packageName;
        }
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
                .setTitle(isTapWindow ? "Double / Triple Tap Window" : "Long Press Hold Duration")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    if (isTapWindow) {
                        settings.setDoubleTapWindowMs(values[which]);
                    } else {
                        settings.setLongPressTimeMs(values[which]);
                    }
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
            keyEventLog.setText("> Could not read a unique hardware descriptor for this button.");
            updateCalibrationStatusText();
            return;
        }

        if (mode == LiveKeyEventBus.CalibrationMode.CAPTURE_HEADPHONE) {
            settings.registerCalibratedHeadset(device.descriptor, device.name);
            keyEventLog.setText("> SAVED WIRED HEADPHONE:\n> " + device.name
                    + "\n> Key: " + HeadphoneDeviceClassifier.describeKeyCode(keyCode));
            Toast.makeText(this, "Wired headphone calibrated: " + device.name, Toast.LENGTH_SHORT).show();
        } else if (mode == LiveKeyEventBus.CalibrationMode.CAPTURE_PHONE_BUILTIN) {
            settings.registerBlockedPhoneDevice(device.descriptor, device.name);
            keyEventLog.setText("> PROTECTED PHONE BUTTON:\n> " + device.name
                    + "\n> Pulsix will NEVER remap buttons from this hardware chip.");
            Toast.makeText(this, "Phone buttons locked & protected", Toast.LENGTH_SHORT).show();
        }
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
