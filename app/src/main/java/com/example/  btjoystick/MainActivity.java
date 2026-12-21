package com.example.btjoystick;

import android.Manifest;
import android.app.*;
import android.bluetooth.*;
import android.content.Intent;
import android.os.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    private static final int[] D = {
        // Report 1: gamepad (16 buttons, D-pad, 4 axes)
        0x05,0x01, 0x09,0x05, 0xA1,0x01, 0x85,0x01,
        0x05,0x09, 0x19,0x01, 0x29,0x10, 0x15,0x00, 0x25,0x01, 0x75,0x01, 0x95,0x10, 0x81,0x02,
        0x05,0x01, 0x09,0x39, 0x15,0x00, 0x25,0x07, 0x35,0x00, 0x46,0x3B,0x01, 0x65,0x14,
        0x75,0x04, 0x95,0x01, 0x81,0x42, 0x65,0x00, 0x45,0x00, 0x81,0x03,
        0x09,0x30, 0x09,0x31, 0x09,0x32, 0x09,0x35,
        0x15,0x81, 0x25,0x7F, 0x75,0x08, 0x95,0x04, 0x81,0x02, 0xC0,
        // Report 2: TV remote
        0x05,0x0C, 0x09,0x01, 0xA1,0x01, 0x85,0x02, 0x15,0x00, 0x26,0xFF,0x03,
        0x19,0x00, 0x2A,0xFF,0x03, 0x75,0x10, 0x95,0x01, 0x81,0x00, 0xC0
    };

    private BluetoothAdapter adapter;
    private BluetoothHidDevice hid;
    private BluetoothDevice host;
    private TextView status;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private byte[] latest, sent = new byte[7];
    private long sentAt;
    private final Runnable flush = this::flushPad;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(this);
        Button visible = new Button(this); visible.setText("Make visible");
        Button connect = new Button(this); connect.setText("Connect");
        Button mode = new Button(this); mode.setText("TV Remote");
        status = new TextView(this); status.setPadding(30, 0, 0, 0);
        bar.addView(visible); bar.addView(connect); bar.addView(mode); bar.addView(status);
        root.addView(bar);
        PadView pad = new PadView(this, this::sendPad, this::sendKey);
        root.addView(pad, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);

        mode.setOnClickListener(v -> mode.setText(pad.toggle() ? "Gamepad" : "TV Remote"));
        visible.setOnClickListener(v -> {
            if (hid == null) { start(); return; }
            startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE));
        });
        connect.setOnClickListener(v -> pickDevice());

        if (Build.VERSION.SDK_INT >= 31)
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_ADVERTISE}, 1);
        else start();
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] results) {
        for (int r : results) if (r != 0) { status.setText("Allow Nearby devices"); return; }
        start();
    }

    private void start() {
        if (hid != null) return;
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != 0) return;
        adapter = getSystemService(BluetoothManager.class).getAdapter();
        if (adapter == null || !adapter.isEnabled()) { status.setText("Turn Bluetooth on"); return; }
        adapter.getProfileProxy(this, new BluetoothProfile.ServiceListener() {
            public void onServiceConnected(int profile, BluetoothProfile proxy) {
                hid = (BluetoothHidDevice) proxy;
                register();
            }
            public void onServiceDisconnected(int profile) { hid = null; host = null; }
        }, BluetoothProfile.HID_DEVICE);
    }

    private void register() {
        byte[] desc = new byte[D.length];
        for (int i = 0; i < D.length; i++) desc[i] = (byte) D[i];
        BluetoothHidDeviceAppSdpSettings sdp = new BluetoothHidDeviceAppSdpSettings(
            "BT Joystick", "Gamepad and remote", "Example",
            BluetoothHidDevice.SUBCLASS2_GAMEPAD, desc);
        BluetoothHidDeviceAppQosSettings qos = new BluetoothHidDeviceAppQosSettings(
            BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT, 800, 9, 0, 11250, 11250);
        hid.registerApp(sdp, null, qos, getMainExecutor(), new BluetoothHidDevice.Callback() {
            @Override public void onAppStatusChanged(BluetoothDevice d, boolean ok) {
                status.setText(ok ? "Ready" : "Not registered");
            }
            @Override public void onConnectionStateChanged(BluetoothDevice d, int state) {
                if (state == BluetoothProfile.STATE_CONNECTED) { host = d; status.setText("Connected"); }
                else if (state == BluetoothProfile.STATE_DISCONNECTED) { host = null; status.setText("Disconnected"); }
            }
        });
    }

    private void pickDevice() {
        if (hid == null) { start(); return; }
        List<BluetoothDevice> list = new ArrayList<>(adapter.getBondedDevices());
        String[] names = new String[list.size()];
        for (int i = 0; i < names.length; i++) names[i] = list.get(i).getName();
        new AlertDialog.Builder(this).setTitle("Paired devices")
            .setItems(names, (d, i) -> hid.connect(list.get(i))).show();
    }

    // Buttons go at once; stick movement is limited so Bluetooth doesn't queue up
    private void sendPad(byte[] r) {
        latest = r;
        handler.removeCallbacks(flush);
        boolean button = r[0] != sent[0] || r[1] != sent[1] || r[2] != sent[2];
        long wait = sentAt + 15 - SystemClock.uptimeMillis();
        if (button || wait <= 0) flushPad();
        else handler.postDelayed(flush, wait);
    }

    private void flushPad() {
        if (hid == null || host == null || Arrays.equals(latest, sent)) return;
        hid.sendReport(host, 1, latest);
        sent = latest;
        sentAt = SystemClock.uptimeMillis();
    }

    private void sendKey(int usage) {
        if (hid != null && host != null)
            hid.sendReport(host, 2, new byte[]{(byte) usage, (byte) (usage >> 8)});
    }

    @Override protected void onDestroy() {
        if (hid != null) {
            hid.unregisterApp();
            adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid);
        }
        super.onDestroy();
    }
}
