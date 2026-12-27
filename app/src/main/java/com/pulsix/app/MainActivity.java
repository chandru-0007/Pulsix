package com.pulsix.app;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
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

    private static final int COLOR_MINT = Color.parseColor("#00E5A3");
    private static final int COLOR_AMBER = Color.parseColor("#FFB020");
    private static final int COLOR_MUTED = Color.parseColor("#94A3B8");

    private WiredAudioMonitor audioMonitor;
    private PulsixSettings settings;

    private TextView connectionBadgePill;
    private TextView wiredStatusText;
    private TextView remoteVolUpSummary;
    private TextView remotePlaySummary;
    private TextView remoteVolDownSummary;
    private View phoneProtectionContainer;
    private TextView phoneProtectionText;

    private TextView accessibilityStatusText;
    private TextView notificationStatusText;
    private TextView batteryStatusText;

    private Button enableAccessibilityButton;
    private Button enableNotificationButton;
    private Button batterySettingsButton;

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
        wiredStatusText = findViewById(R.id.wiredStatusText);
        remoteVolUpSummary = findViewById(R.id.remoteVolUpSummary);
        remotePlaySummary = findViewById(R.id.remotePlaySummary);
        remoteVolDownSummary = findViewById(R.id.remoteVolDownSummary);
        phoneProtectionContainer = findViewById(R.id.phoneProtectionContainer);
        phoneProtectionText = findViewById(R.id.phoneProtectionText);

        accessibilityStatusText = findViewById(R.id.accessibilityStatusText);
        notificationStatusText = findViewById(R.id.notificationStatusText);
        batteryStatusText = findViewById(R.id.batteryStatusText);

        enableAccessibilityButton = findViewById(R.id.enableAccessibilityButton);
        enableNotificationButton = findViewById(R.id.enableNotificationButton);
        batterySettingsButton = findViewById(R.id.batterySettingsButton);

        findViewById(R.id.remoteVolUpCard).setOnClickListener(v ->
                openCustomizer(ConfigureActivity.TAB_BUTTONS, LogicalButton.VOLUME_UP));
        findViewById(R.id.remotePlayCard).setOnClickListener(v ->
                openCustomizer(ConfigureActivity.TAB_BUTTONS, LogicalButton.PLAY_PAUSE));
        findViewById(R.id.remoteVolDownCard).setOnClickListener(v ->
                openCustomizer(ConfigureActivity.TAB_BUTTONS, LogicalButton.VOLUME_DOWN));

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
                        + "Tip: On Android 13+ sideloaded APKs, if the toggle is restricted, go to Phone Settings -> Apps -> Pulsix -> three-dot menu -> \"Allow restricted settings\".")
                .setPositiveButton("Open Settings", (dialog, which) ->
                        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void updateStatusUi() {
        boolean wiredConnected = audioMonitor.isWiredAudioConnected();
        if (wiredConnected) {
            connectionBadgePill.setText("● WIRED ACTIVE");
            connectionBadgePill.setTextColor(COLOR_MINT);
            connectionBadgePill.setBackgroundResource(R.drawable.bg_pill_mint);
            wiredStatusText.setText(audioMonitor.describeConnectedWiredDevices());
            wiredStatusText.setTextColor(COLOR_MINT);
        } else {
            connectionBadgePill.setText("● STANDBY");
            connectionBadgePill.setTextColor(COLOR_MUTED);
            connectionBadgePill.setBackgroundResource(R.drawable.bg_pill_muted);
            wiredStatusText.setText("No wired headphones plugged in — phone stays 100% normal");
            wiredStatusText.setTextColor(COLOR_MUTED);
        }

        remoteVolUpSummary.setText(buildButtonLine(LogicalButton.VOLUME_UP));
        remotePlaySummary.setText(buildButtonLine(LogicalButton.PLAY_PAUSE));
        remoteVolDownSummary.setText(buildButtonLine(LogicalButton.VOLUME_DOWN));

        boolean accessibilityActive = PulsixAccessibilityService.isServiceEnabled(this);
        if (accessibilityActive) {
            accessibilityStatusText.setText("Active — Ready for wired headphone input");
            accessibilityStatusText.setTextColor(COLOR_MINT);
            enableAccessibilityButton.setText("Settings");
        } else {
            accessibilityStatusText.setText("Required — Tap Enable to activate");
            accessibilityStatusText.setTextColor(COLOR_AMBER);
            enableAccessibilityButton.setText("Enable");
        }

        boolean notificationActive = PulsixNotificationListener.isEnabled(this);
        if (notificationActive) {
            notificationStatusText.setText("Active — Full Repeat/Shuffle/Restart support");
            notificationStatusText.setTextColor(COLOR_MINT);
            enableNotificationButton.setText("Settings");
        } else {
            notificationStatusText.setText("Optional — For Repeat, Shuffle & Restart");
            notificationStatusText.setTextColor(COLOR_MUTED);
            enableNotificationButton.setText("Enable");
        }

        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        boolean unrestricted = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        if (unrestricted) {
            batteryStatusText.setText("Unrestricted — Protected in background");
            batteryStatusText.setTextColor(COLOR_MINT);
            batterySettingsButton.setText("Settings");
        } else {
            batteryStatusText.setText("Optimized — Set Unrestricted for reliability");
            batteryStatusText.setTextColor(COLOR_AMBER);
            batterySettingsButton.setText("Allow");
        }

        if (settings.isAllowSharedInternalVolumeDevice()) {
            phoneProtectionContainer.setBackgroundResource(R.drawable.bg_pill_amber);
            phoneProtectionText.setText("Warning: Shared-chip fallback ON (overrides shared volume while wired)");
            phoneProtectionText.setTextColor(COLOR_AMBER);
        } else {
            phoneProtectionContainer.setBackgroundResource(R.drawable.bg_pill_mint);
            int blockedCount = settings.getBlockedPhoneDescriptors().size();
            String extra = blockedCount > 0 ? " + " + blockedCount + " locked" : "";
            phoneProtectionText.setText("Phone side Vol+/Vol− & Calls: Protected (Normal" + extra + ")");
            phoneProtectionText.setTextColor(COLOR_MINT);
        }
    }

    private String buildButtonLine(LogicalButton button) {
        StringBuilder sb = new StringBuilder();
        sb.append("1× ").append(settings.getAction(button, PressGesture.SINGLE).getLabel());

        ButtonAction dbl = settings.getAction(button, PressGesture.DOUBLE);
        if (dbl.isAssigned()) {
            sb.append(" • 2× ").append(dbl.getLabel());
        }
        ButtonAction triple = settings.getAction(button, PressGesture.TRIPLE);
        if (triple.isAssigned()) {
            sb.append(" • 3× ").append(triple.getLabel());
        }
        ButtonAction lng = settings.getAction(button, PressGesture.LONG);
        if (lng.isAssigned()) {
            sb.append(" • Hold ").append(lng.getLabel());
        }
        return sb.toString();
    }
}
