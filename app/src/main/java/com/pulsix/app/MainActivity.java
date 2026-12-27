package com.pulsix.app;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.widget.Button;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class MainActivity extends AppCompatActivity {

    private static final int COLOR_GREEN = Color.parseColor("#4ADE80");
    private static final int COLOR_AMBER = Color.parseColor("#FBBF24");
    private static final int COLOR_MUTED = Color.parseColor("#A5ADBD");

    private WiredAudioMonitor audioMonitor;
    private PulsixSettings settings;

    private TextView wiredStatusText;
    private TextView accessibilityStatusText;
    private TextView notificationStatusText;
    private TextView batteryStatusText;
    private TextView mappingSummaryText;
    private TextView phoneProtectionText;

    private Button enableAccessibilityButton;
    private Button enableNotificationButton;
    private Button batterySettingsButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        audioMonitor = new WiredAudioMonitor(this);
        settings = new PulsixSettings(this);

        wiredStatusText = findViewById(R.id.wiredStatusText);
        accessibilityStatusText = findViewById(R.id.accessibilityStatusText);
        notificationStatusText = findViewById(R.id.notificationStatusText);
        batteryStatusText = findViewById(R.id.batteryStatusText);
        mappingSummaryText = findViewById(R.id.mappingSummaryText);
        phoneProtectionText = findViewById(R.id.phoneProtectionText);

        enableAccessibilityButton = findViewById(R.id.enableAccessibilityButton);
        enableNotificationButton = findViewById(R.id.enableNotificationButton);
        batterySettingsButton = findViewById(R.id.batterySettingsButton);

        Button configureButton = findViewById(R.id.configureButton);
        Button testCalibrateButton = findViewById(R.id.testCalibrateButton);

        configureButton.setOnClickListener(v ->
                startActivity(new Intent(this, ConfigureActivity.class))
        );

        testCalibrateButton.setOnClickListener(v -> {
            Intent intent = new Intent(this, ConfigureActivity.class);
            intent.putExtra(ConfigureActivity.EXTRA_SCROLL_TO_TESTER, true);
            startActivity(intent);
        });

        enableAccessibilityButton.setOnClickListener(v -> showAccessibilityGuide());

        enableNotificationButton.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        );

        batterySettingsButton.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        );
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
                .setMessage("In the Accessibility settings screen:\n\n"
                        + "1. Tap \"Installed services\" or \"Downloaded apps\" (if shown).\n"
                        + "2. Select \"Pulsix Button Control\".\n"
                        + "3. Turn it ON.\n\n"
                        + "Note: If your phone restricts sideloaded apps, go to Phone Settings -> Apps -> Pulsix -> three-dot menu -> \"Allow restricted settings\".")
                .setPositiveButton("Open Settings", (dialog, which) ->
                        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void updateStatusUi() {
        boolean wiredConnected = audioMonitor.isWiredAudioConnected();
        if (wiredConnected) {
            wiredStatusText.setText("Connected: " + audioMonitor.describeConnectedWiredDevices());
            wiredStatusText.setTextColor(COLOR_GREEN);
        } else {
            wiredStatusText.setText("Not plugged in — Phone buttons stay 100% normal");
            wiredStatusText.setTextColor(COLOR_MUTED);
        }

        boolean accessibilityActive = PulsixAccessibilityService.isServiceEnabled(this);
        if (accessibilityActive) {
            accessibilityStatusText.setText("Active (Listening for wired headphones)");
            accessibilityStatusText.setTextColor(COLOR_GREEN);
            enableAccessibilityButton.setText("Settings");
        } else {
            accessibilityStatusText.setText("Not enabled — Tap Enable to activate");
            accessibilityStatusText.setTextColor(COLOR_AMBER);
            enableAccessibilityButton.setText("Enable");
        }

        boolean notificationActive = PulsixNotificationListener.isEnabled(this);
        if (notificationActive) {
            notificationStatusText.setText("Active (Full player + Repeat/Restart support)");
            notificationStatusText.setTextColor(COLOR_GREEN);
            enableNotificationButton.setText("Settings");
        } else {
            notificationStatusText.setText("Optional — Enable for Repeat/Shuffle/Restart");
            notificationStatusText.setTextColor(COLOR_MUTED);
            enableNotificationButton.setText("Enable");
        }

        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        boolean unrestricted = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        if (unrestricted) {
            batteryStatusText.setText("Unrestricted (Protected from background stop)");
            batteryStatusText.setTextColor(COLOR_GREEN);
            batterySettingsButton.setText("Settings");
        } else {
            batteryStatusText.setText("Optimized — Set Pulsix to Unrestricted for reliability");
            batteryStatusText.setTextColor(COLOR_AMBER);
            batterySettingsButton.setText("Allow");
        }

        mappingSummaryText.setText(settings.buildShortSummary());

        if (settings.isAllowSharedInternalVolumeDevice()) {
            phoneProtectionText.setText("Warning: Shared-chip fallback enabled (overrides shared internal volume while wired headphones are plugged in)");
            phoneProtectionText.setTextColor(COLOR_AMBER);
        } else {
            int blockedCount = settings.getBlockedPhoneDescriptors().size();
            String extra = blockedCount > 0 ? " + " + blockedCount + " locked" : "";
            phoneProtectionText.setText("Phone side Volume Up/Down: Protected (Normal" + extra + ")");
            phoneProtectionText.setTextColor(COLOR_GREEN);
        }
    }
}
