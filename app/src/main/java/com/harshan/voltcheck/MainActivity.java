package com.harshan.voltcheck;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final String PREFS_NAME = "voltcheck_prefs";
    private static final String CHANNEL_ID = "voltcheck_alerts";

    private WattGaugeView wattGauge;
    private TextView tvStatus, tvCurrent, tvVoltage, tvTemp, tvEta, tvDiagnosis, tvProfilesList;
    private Button tabLive, tabTest, tabProfiles, tabAlerts, btnDiagnose, btnSaveProfile;
    private LinearLayout panelLive, panelTest, panelProfiles, panelAlerts;
    private EditText etProfileName;
    private Switch swHeatAlert, swSlowAlert, swTargetAlert, swVibrate;

    private BatteryManager batteryManager;
    private SharedPreferences prefs;
    private final Handler handler = new Handler();

    private boolean isCharging = false;
    private float batteryTemp = 0f;
    private float batteryVoltage = 0f;
    private int batteryLevel = 0;
    private double lastWatts = 0.0;
    private double lastCurrentMa = 0.0;

    private boolean isTesting = false;
    private final List<Double> wattSamples = new ArrayList<>();
    private long lastAlertTime = 0;
    private boolean targetNotified = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        batteryManager = (BatteryManager) getSystemService(Context.BATTERY_SERVICE);
        createNotificationChannel();

        bindViews();
        bindTabs();
        loadAlertSwitches();
        renderProfiles();

        Intent sticky = registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (sticky != null) {
            applyBatteryIntent(sticky);
        }

        btnDiagnose.setOnClickListener(v -> startBottleneckTest());
        btnSaveProfile.setOnClickListener(v -> saveCurrentProfile());

        handler.post(updateRunnable);
    }

    private void bindViews() {
        wattGauge = findViewById(R.id.wattGauge);
        tvStatus = findViewById(R.id.tvStatus);
        tvCurrent = findViewById(R.id.tvCurrent);
        tvVoltage = findViewById(R.id.tvVoltage);
        tvTemp = findViewById(R.id.tvTemp);
        tvEta = findViewById(R.id.tvEta);
        tvDiagnosis = findViewById(R.id.tvDiagnosis);
        tvProfilesList = findViewById(R.id.tvProfilesList);

        tabLive = findViewById(R.id.tabLive);
        tabTest = findViewById(R.id.tabTest);
        tabProfiles = findViewById(R.id.tabProfiles);
        tabAlerts = findViewById(R.id.tabAlerts);

        panelLive = findViewById(R.id.panelLive);
        panelTest = findViewById(R.id.panelTest);
        panelProfiles = findViewById(R.id.panelProfiles);
        panelAlerts = findViewById(R.id.panelAlerts);

        etProfileName = findViewById(R.id.etProfileName);
        btnDiagnose = findViewById(R.id.btnDiagnose);
        btnSaveProfile = findViewById(R.id.btnSaveProfile);

        swHeatAlert = findViewById(R.id.swHeatAlert);
        swSlowAlert = findViewById(R.id.swSlowAlert);
        swTargetAlert = findViewById(R.id.swTargetAlert);
        swVibrate = findViewById(R.id.swVibrate);
    }

    private void bindTabs() {
        tabLive.setOnClickListener(v -> selectTab(0));
        tabTest.setOnClickListener(v -> selectTab(1));
        tabProfiles.setOnClickListener(v -> selectTab(2));
        tabAlerts.setOnClickListener(v -> selectTab(3));
    }

    private void selectTab(int index) {
        panelLive.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
        panelTest.setVisibility(index == 1 ? View.VISIBLE : View.GONE);
        panelProfiles.setVisibility(index == 2 ? View.VISIBLE : View.GONE);
        panelAlerts.setVisibility(index == 3 ? View.VISIBLE : View.GONE);

        Button[] tabs = {tabLive, tabTest, tabProfiles, tabAlerts};
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    i == index ? 0xFF1F6FEB : 0xFF21262D));
        }
    }

    private void loadAlertSwitches() {
        swHeatAlert.setChecked(prefs.getBoolean("heat_alert", true));
        swSlowAlert.setChecked(prefs.getBoolean("slow_alert", true));
        swTargetAlert.setChecked(prefs.getBoolean("target_alert", true));
        swVibrate.setChecked(prefs.getBoolean("vibrate_alert", true));

        swHeatAlert.setOnCheckedChangeListener((b, c) -> prefs.edit().putBoolean("heat_alert", c).apply());
        swSlowAlert.setOnCheckedChangeListener((b, c) -> prefs.edit().putBoolean("slow_alert", c).apply());
        swTargetAlert.setOnCheckedChangeListener((b, c) -> prefs.edit().putBoolean("target_alert", c).apply());
        swVibrate.setOnCheckedChangeListener((b, c) -> prefs.edit().putBoolean("vibrate_alert", c).apply());
    }

    private void saveCurrentProfile() {
        String name = etProfileName.getText().toString().trim();
        if (name.isEmpty()) name = "Charger #" + (prefs.getInt("profile_count", 0) + 1);
        int count = prefs.getInt("profile_count", 0) + 1;
        String entry = String.format(Locale.US, "• %s — %.1f W (%.0f mA, %.1f°C)",
                name, lastWatts, lastCurrentMa, batteryTemp);
        String existing = prefs.getString("profiles_text", "");
        prefs.edit()
                .putInt("profile_count", count)
                .putString("profiles_text", entry + (existing.isEmpty() ? "" : "\n" + existing))
                .apply();
        etProfileName.setText("");
        renderProfiles();
    }

    private void renderProfiles() {
        String saved = prefs.getString("profiles_text", "");
        tvProfilesList.setText(saved.isEmpty() ? "No saved charger profiles yet." : saved);
    }

    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent != null) applyBatteryIntent(intent);
        }
    };

    private void applyBatteryIntent(Intent intent) {
        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL;
        int tempRaw = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
        if (tempRaw > 0) batteryTemp = tempRaw / 10.0f;
        int voltRaw = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
        if (voltRaw > 0) batteryVoltage = voltRaw / 1000.0f;
        int levelRaw = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        if (levelRaw >= 0) batteryLevel = levelRaw;
    }

    private final Runnable updateRunnable = new Runnable() {
        @Override
        public void run() {
            wattGauge.stepPulse();
            updateReadings();
            handler.postDelayed(this, 1000);
        }
    };

    private void updateReadings() {
        long uA = Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP
                ? batteryManager.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) : 0L;
        double currentMa = Math.abs(uA) / 1000.0;
        if (currentMa < 10 && Math.abs(uA) > 50) currentMa = Math.abs(uA);

        boolean activePower = isCharging || currentMa > 250.0;
        boolean hasRealV = batteryVoltage > 0.5f;
        double effV = hasRealV ? batteryVoltage : 4.0;
        double watts = (currentMa / 1000.0) * effV;

        lastWatts = watts;
        lastCurrentMa = currentMa;

        tvCurrent.setText(String.format(Locale.US, "%.0f mA", currentMa));
        tvVoltage.setText(hasRealV ? String.format(Locale.US, "%.2f V", batteryVoltage) : "4.00 V (est.)");
        tvTemp.setText(String.format(Locale.US, "%.1f °C", batteryTemp));
        wattGauge.setTelemetry((float) watts, batteryTemp, activePower);

        if (activePower) {
            tvStatus.setText("Charging • Level: " + batteryLevel + "%");
            if (currentMa > 100) {
                double remMah = 5000.0 * ((100 - batteryLevel) / 100.0);
                tvEta.setText(((int) ((remMah / currentMa) * 60)) + " min");
            } else {
                tvEta.setText("Calculating...");
            }
            if (isTesting) wattSamples.add(watts);

            if (swTargetAlert.isChecked() && batteryLevel >= 80 && !targetNotified) {
                sendAlert("80% Health Target Reached", "Unplugging now helps preserve battery lifespan.");
                targetNotified = true;
            }
            if (System.currentTimeMillis() - lastAlertTime > 120000) {
                if (swHeatAlert.isChecked() && batteryTemp >= 41.0f) {
                    sendAlert("High Battery Heat", "Battery is at " + batteryTemp + "°C.");
                    lastAlertTime = System.currentTimeMillis();
                } else if (swSlowAlert.isChecked() && watts < 8.0 && batteryLevel < 80) {
                    sendAlert("Slow Charging Detected", "Only " + String.format(Locale.US, "%.1f W", watts) + ".");
                    lastAlertTime = System.currentTimeMillis();
                }
            }
        } else {
            targetNotified = false;
            tvStatus.setText("Unplugged • Level: " + batteryLevel + "%");
            tvEta.setText("--");
        }
    }

    private void startBottleneckTest() {
        if (!isCharging && lastCurrentMa <= 250.0) {
            tvDiagnosis.setText("Please plug in your charger first, then run the 10s test.");
            return;
        }
        isTesting = true;
        wattSamples.clear();
        btnDiagnose.setEnabled(false);
        btnDiagnose.setText("Scanning 10s...");
        handler.postDelayed(this::finishBottleneckTest, 10000);
    }

    private void finishBottleneckTest() {
        isTesting = false;
        btnDiagnose.setEnabled(true);
        btnDiagnose.setText("Run 10s Cable / Adapter Test");
        if (wattSamples.isEmpty()) {
            tvDiagnosis.setText("No samples captured. Keep charger plugged in.");
            return;
        }
        double minW = Double.MAX_VALUE, maxW = 0, sumW = 0;
        for (double w : wattSamples) {
            if (w < minW) minW = w;
            if (w > maxW) maxW = w;
            sumW += w;
        }
        double avgW = sumW / wattSamples.size();
        double dropPct = maxW > 0 ? ((maxW - minW) / maxW) * 100.0 : 0;

        if (batteryTemp >= 39.5f) {
            tvDiagnosis.setText("RESULT: THERMAL THROTTLING at " + batteryTemp + "°C.");
        } else if (avgW < 8.0) {
            tvDiagnosis.setText(String.format(Locale.US, "RESULT: ADAPTER / HANDSHAKE ISSUE (avg %.1f W).", avgW));
        } else if (dropPct > 28.0) {
            tvDiagnosis.setText(String.format(Locale.US, "RESULT: CABLE / PORT DROP (%.0f%% swing).", dropPct));
        } else {
            tvDiagnosis.setText(String.format(Locale.US, "RESULT: HEALTHY (avg %.1f W, %.0f%% swing).", avgW, dropPct));
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "VoltCheck Alerts", NotificationManager.IMPORTANCE_HIGH);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(ch);
        }
    }

    private void sendAlert(String title, String msg) {
        if (swVibrate.isChecked()) {
            Vibrator vib = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (vib != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(250, VibrationEffect.DEFAULT_AMPLITUDE));
            }
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.ic_lock_idle_charging)
                .setContentTitle(title)
                .setContentText(msg)
                .setAutoCancel(true);
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.notify((int) System.currentTimeMillis(), b.build());
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(updateRunnable);
        try { unregisterReceiver(batteryReceiver); } catch (Exception ignored) {}
    }
}
