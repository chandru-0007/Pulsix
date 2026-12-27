package com.pulsix.app;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

public class MainActivity extends AppCompatActivity {

    private static final int COLOR_ACTIVE_GREEN = Color.parseColor("#34C759");
    private static final int COLOR_CAUTION_AMBER = Color.parseColor("#FF9F0A");
    private static final int COLOR_PRIMARY = Color.parseColor("#F5F5F7");
    private static final int COLOR_SECONDARY = Color.parseColor("#9A9AA0");
    private static final int COLOR_BLACK = Color.parseColor("#000000");

    private WiredAudioMonitor audioMonitor;
    private PulsixSettings settings;

    private View connectionBadgePill;
    private View connectionBadgeDot;
    private TextView connectionBadgeText;
    private TextView wiredStatusText;
    private TextView activeModeSummaryText;

    private View phoneProtectionContainer;
    private TextView phoneProtectionText;

    private TextView quickVolUpActionText;
    private TextView quickPlayActionText;
    private TextView quickVolDownActionText;

    private View allSystemsReadyBanner;
    private View setupAttentionCard;
    private View accessibilitySetupRow;
    private View notificationSetupRow;
    private View batterySetupRow;

    private TextView accessibilityStatusText;
    private TextView notificationStatusText;
    private TextView batteryStatusText;

    private TextView enableAccessibilityButton;
    private TextView enableNotificationButton;
    private TextView batterySettingsButton;

    private boolean forceShowSetupCard = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(false);
        controller.setAppearanceLightNavigationBars(false);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        audioMonitor = new WiredAudioMonitor(this);
        settings = new PulsixSettings(this);

        connectionBadgePill = findViewById(R.id.connectionBadgePill);
        connectionBadgeDot = findViewById(R.id.connectionBadgeDot);
        connectionBadgeText = findViewById(R.id.connectionBadgeText);
        wiredStatusText = findViewById(R.id.wiredStatusText);
        activeModeSummaryText = findViewById(R.id.activeModeSummaryText);

        phoneProtectionContainer = findViewById(R.id.phoneProtectionContainer);
        phoneProtectionText = findViewById(R.id.phoneProtectionText);

        quickVolUpActionText = findViewById(R.id.quickVolUpActionText);
        quickPlayActionText = findViewById(R.id.quickPlayActionText);
        quickVolDownActionText = findViewById(R.id.quickVolDownActionText);

        allSystemsReadyBanner = findViewById(R.id.allSystemsReadyBanner);
        setupAttentionCard = findViewById(R.id.setupAttentionCard);
        accessibilitySetupRow = findViewById(R.id.accessibilitySetupRow);
        notificationSetupRow = findViewById(R.id.notificationSetupRow);
        batterySetupRow = findViewById(R.id.batterySetupRow);

        accessibilityStatusText = findViewById(R.id.accessibilityStatusText);
        notificationStatusText = findViewById(R.id.notificationStatusText);
        batteryStatusText = findViewById(R.id.batteryStatusText);

        enableAccessibilityButton = findViewById(R.id.enableAccessibilityButton);
        enableNotificationButton = findViewById(R.id.enableNotificationButton);
        batterySettingsButton = findViewById(R.id.batterySettingsButton);

        findViewById(R.id.quickOverviewCard).setOnClickListener(v ->
                openCustomizer(ConfigureActivity.TAB_BUTTONS, LogicalButton.PLAY_PAUSE));
        findViewById(R.id.quickVolUpCol).setOnClickListener(v ->
                openCustomizer(ConfigureActivity.TAB_BUTTONS, LogicalButton.VOLUME_UP));
        findViewById(R.id.quickPlayCol).setOnClickListener(v ->
                openCustomizer(ConfigureActivity.TAB_BUTTONS, LogicalButton.PLAY_PAUSE));
        findViewById(R.id.quickVolDownCol).setOnClickListener(v ->
                openCustomizer(ConfigureActivity.TAB_BUTTONS, LogicalButton.VOLUME_DOWN));

        allSystemsReadyBanner.setOnClickListener(v -> {
            forceShowSetupCard = !forceShowSetupCard;
            updateStatusUi();
        });

        findViewById(R.id.configureButton).setOnClickListener(v ->
                openCustomizer(ConfigureActivity.TAB_BUTTONS, null));

        findViewById(R.id.testCalibrateButton).setOnClickListener(v ->
                openCustomizer(ConfigureActivity.TAB_CALIBRATE, null));

        enableAccessibilityButton.setOnClickListener(v -> showAccessibilityGuide());

        enableNotificationButton.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        );

        batterySettingsButton.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        );
    }

    private void openCustomizer(int initialTab, LogicalButton focusButton) {
        Intent intent = new Intent(this, ConfigureActivity.class);
        intent.putExtra(ConfigureActivity.EXTRA_INITIAL_TAB, initialTab);
        if (focusButton != null) {
            intent.putExtra(ConfigureActivity.EXTRA_FOCUS_BUTTON, focusButton.name());
        }
        startActivity(intent);
    }

    @Override
    protected void onStart() {
        super.onStart();
        audioMonitor.startMonitoring(wiredConnected -> updateStatusUi());
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStatusUi();
    }

    @Override
    protected void onStop() {
        audioMonitor.stopMonitoring();
        super.onStop();
    }

    private void showAccessibilityGuide() {
        if (PulsixAccessibilityService.isServiceEnabled(this)) {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Enable Pulsix Button Control")
                .setMessage("In Accessibility settings:\n\n"
                        + "1. Tap \"Installed services\" or \"Downloaded apps\" (if shown).\n"
                        + "2. Select \"Pulsix Button Control\".\n"
                        + "3. Turn it ON.\n\n"
                        + "Note: Pulsix only monitors wired headphone key events and never reads screen content.")
                .setPositiveButton("Open Settings", (dialog, which) ->
                        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void updateStatusUi() {
        boolean wiredConnected = audioMonitor.isWiredAudioConnected();
        if (wiredConnected) {
            connectionBadgePill.setBackgroundResource(R.drawable.bg_pill_mint);
            connectionBadgeDot.setVisibility(View.VISIBLE);
            connectionBadgeText.setText("ACTIVE");
            connectionBadgeText.setTextColor(COLOR_ACTIVE_GREEN);
            wiredStatusText.setText(audioMonitor.describeConnectedWiredDevices());
        } else {
            connectionBadgePill.setBackgroundResource(R.drawable.bg_pill_muted);
            connectionBadgeDot.setVisibility(View.GONE);
            connectionBadgeText.setText("● STANDBY");
            connectionBadgeText.setTextColor(COLOR_SECONDARY);
            wiredStatusText.setText("No Wired Headset Connected");
        }

        String wiredRule = settings.isRequireWiredConnection() ? "Wired Only" : "All External Audio";
        String callRule = settings.isPreserveDuringCalls() ? "Calls Preserved" : "Always Active";
        activeModeSummaryText.setText(wiredRule + " · " + callRule);

        quickVolUpActionText.setText(
                ButtonActionPickerHelper.getPrimaryActionLabel(this, settings, LogicalButton.VOLUME_UP));
        quickPlayActionText.setText(
                ButtonActionPickerHelper.getPrimaryActionLabel(this, settings, LogicalButton.PLAY_PAUSE));
        quickVolDownActionText.setText(
                ButtonActionPickerHelper.getPrimaryActionLabel(this, settings, LogicalButton.VOLUME_DOWN));

        if (settings.isAllowSharedInternalVolumeDevice()) {
            phoneProtectionContainer.setBackgroundResource(R.drawable.bg_pill_amber);
            phoneProtectionText.setText("Caution: Shared chip fallback ON while wired");
            phoneProtectionText.setTextColor(COLOR_CAUTION_AMBER);
        } else {
            phoneProtectionContainer.setBackgroundResource(R.drawable.bg_pill_mint);
            int blockedCount = settings.getBlockedPhoneDescriptors().size();
            String extra = blockedCount > 0 ? " (" + blockedCount + " locked)" : "";
            phoneProtectionText.setText("Side Vol & Calls Protected" + extra);
            phoneProtectionText.setTextColor(COLOR_ACTIVE_GREEN);
        }

        boolean accessibilityActive = PulsixAccessibilityService.isServiceEnabled(this);
        boolean notificationActive = PulsixNotificationListener.isEnabled(this);
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        boolean batteryUnrestricted = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());

        boolean allReady = accessibilityActive && notificationActive && batteryUnrestricted;

        if (allReady) {
            allSystemsReadyBanner.setVisibility(View.VISIBLE);
            setupAttentionCard.setVisibility(forceShowSetupCard ? View.VISIBLE : View.GONE);
        } else {
            allSystemsReadyBanner.setVisibility(View.GONE);
            setupAttentionCard.setVisibility(View.VISIBLE);
            forceShowSetupCard = false;
        }

        accessibilitySetupRow.setVisibility(
                (!accessibilityActive || forceShowSetupCard) ? View.VISIBLE : View.GONE);
        notificationSetupRow.setVisibility(
                (!notificationActive || forceShowSetupCard) ? View.VISIBLE : View.GONE);
        batterySetupRow.setVisibility(
                (!batteryUnrestricted || forceShowSetupCard) ? View.VISIBLE : View.GONE);

        if (accessibilityActive) {
            accessibilityStatusText.setText("Active · Listening for wired keys");
            accessibilityStatusText.setTextColor(COLOR_ACTIVE_GREEN);
            styleSetupPill(enableAccessibilityButton, "Settings", false);
        } else {
            accessibilityStatusText.setText("Required to remap wired buttons");
            accessibilityStatusText.setTextColor(COLOR_CAUTION_AMBER);
            styleSetupPill(enableAccessibilityButton, "Enable", true);
        }

        if (notificationActive) {
            notificationStatusText.setText("Active · Repeat, Shuffle & Restart ready");
            notificationStatusText.setTextColor(COLOR_ACTIVE_GREEN);
            styleSetupPill(enableNotificationButton, "Settings", false);
        } else {
            notificationStatusText.setText("Optional · Enables Repeat & Restart");
            notificationStatusText.setTextColor(COLOR_SECONDARY);
            styleSetupPill(enableNotificationButton, "Enable", false);
        }

        if (batteryUnrestricted) {
            batteryStatusText.setText("Unrestricted · Background reliable");
            batteryStatusText.setTextColor(COLOR_ACTIVE_GREEN);
            styleSetupPill(batterySettingsButton, "Settings", false);
        } else {
            batteryStatusText.setText("Allow unrestricted battery usage");
            batteryStatusText.setTextColor(COLOR_CAUTION_AMBER);
            styleSetupPill(batterySettingsButton, "Allow", true);
        }
    }

    private void styleSetupPill(TextView pill, String label, boolean primaryWhite) {
        pill.setText(label);
        if (primaryWhite) {
            pill.setBackgroundResource(R.drawable.bg_pill_white);
            pill.setTextColor(COLOR_BLACK);
        } else {
            pill.setBackgroundResource(R.drawable.bg_pill_dark);
            pill.setTextColor(COLOR_PRIMARY);
        }
    }
}
